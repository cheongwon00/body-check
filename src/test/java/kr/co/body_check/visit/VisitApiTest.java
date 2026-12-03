package kr.co.body_check.visit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import kr.co.body_check.global.web.RaterKey;
import kr.co.body_check.visit.domain.DailyVisit;
import kr.co.body_check.visit.repository.DailyVisitRepository;
import kr.co.body_check.visit.service.VisitRecorder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * 일별 방문자 기록 테스트.
 *
 * 이 테스트로 확인하지 못하는 것:
 * - Prometheus, Grafana 연결: 실제로 띄워서 확인한다.
 * - 날짜가 바뀌는 순간(자정)의 동작.
 */
@SpringBootTest
@ActiveProfiles("test")
class VisitApiTest {

	private static final String VISITOR_A = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa";
	private static final String VISITOR_B = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb";

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private DailyVisitRepository dailyVisitRepository;

	@Autowired
	private VisitRecorder visitRecorder;

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		dailyVisitRepository.deleteAll();
		visitRecorder.clearCache();
	}

	@Test
	void 같은_브라우저는_하루에_한_번만_센다() throws Exception {
		visit("/api/images", VISITOR_A);
		visit("/api/rankings", VISITOR_A);
		visit("/api/images", VISITOR_A.toUpperCase());
		visit("/api/images", VISITOR_B);

		LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));
		assertThat(dailyVisitRepository.countByVisitDate(today)).isEqualTo(2);
		assertThat(dailyVisitRepository.findAll())
				.extracting(DailyVisit::getVisitorKey)
				.containsExactlyInAnyOrder(VISITOR_A, VISITOR_B);
	}

	@Test
	void 서버가_기억을_잃어도_같은_줄이_두_번_들어가지_않는다() throws Exception {
		visit("/api/images", VISITOR_A);
		// 서버를 다시 켠 것처럼 메모리의 기억만 지운다.
		visitRecorder.clearCache();
		visit("/api/images", VISITOR_A);

		assertThat(dailyVisitRepository.count()).isEqualTo(1);
	}

	@Test
	void 식별값이_없거나_틀려도_요청은_되고_방문자로는_세지_않는다() throws Exception {
		mockMvc.perform(get("/api/images")).andExpect(status().isOk());
		visit("/api/images", "not-a-uuid");

		assertThat(dailyVisitRepository.count()).isZero();
	}

	@Test
	void 운영자_API와_상태_확인은_세지_않는다() throws Exception {
		mockMvc.perform(get("/api/admin/images").header(RaterKey.HEADER, VISITOR_A))
				.andExpect(status().isUnauthorized());
		visit("/api/health", VISITOR_A);

		assertThat(dailyVisitRepository.count()).isZero();
	}

	private void visit(String path, String visitorKey) throws Exception {
		mockMvc.perform(get(path).header(RaterKey.HEADER, visitorKey)).andExpect(status().isOk());
	}
}
