package kr.co.body_check.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import kr.co.body_check.inquiry.domain.Inquiry;
import kr.co.body_check.inquiry.domain.InquiryStatus;
import kr.co.body_check.inquiry.repository.InquiryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@ActiveProfiles("test")
class InquiryApiTest {

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private InquiryRepository inquiryRepository;

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		inquiryRepository.deleteAll();
	}

	@Test
	void 문의를_남기면_미처리_상태로_저장된다() throws Exception {
		create("  사진을 지우고 싶은데 비밀번호를 잊었어요.\\n닉네임은 테스트입니다.  ")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNumber());

		assertThat(inquiryRepository.count()).isEqualTo(1);
		Inquiry saved = inquiryRepository.findAll().get(0);
		// 앞뒤 공백은 잘리고, 줄바꿈은 그대로 남는다.
		assertThat(saved.getContent()).isEqualTo("사진을 지우고 싶은데 비밀번호를 잊었어요.\n닉네임은 테스트입니다.");
		assertThat(saved.getStatus()).isEqualTo(InquiryStatus.PENDING);
		assertThat(saved.getCreatedAt()).isNotNull();
		assertThat(saved.getProcessedAt()).isNull();
	}

	@Test
	void 내용이_비어_있으면_거절한다() throws Exception {
		create("").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INQUIRY"));
		create("   ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INQUIRY"));
		mockMvc.perform(post("/api/inquiries").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INQUIRY"));

		assertThat(inquiryRepository.count()).isZero();
	}

	@Test
	void 천_자까지_받고_넘으면_거절한다() throws Exception {
		create("가".repeat(1000)).andExpect(status().isCreated());
		create("가".repeat(1001))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INQUIRY"));

		assertThat(inquiryRepository.count()).isEqualTo(1);
	}

	private ResultActions create(String content) throws Exception {
		String escaped = content.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
		return mockMvc.perform(post("/api/inquiries")
				.contentType(MediaType.APPLICATION_JSON)
				.characterEncoding("UTF-8")
				.content("{\"content\":\"" + escaped + "\"}"));
	}
}
