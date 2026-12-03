package kr.co.body_check.ranking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import kr.co.body_check.image.domain.Image;
import kr.co.body_check.image.repository.ImageRepository;
import kr.co.body_check.rating.repository.RatingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

/**
 * 랭킹 API 테스트. 평가 API 가 아직 없어서, 집계 쿼리(applyRating)를 직접 불러 점수를 만든다.
 * 그래서 이 테스트는 applyRating 이 합계, 개수, 평균을 올바르게 갱신하는지도 함께 확인한다.
 */
@SpringBootTest
@ActiveProfiles("test")
class RankingApiTest {

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private ImageRepository imageRepository;

	@Autowired
	private RatingRepository ratingRepository;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private PasswordEncoder passwordEncoder;

	private MockMvc mockMvc;
	private TransactionTemplate transaction;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		transaction = new TransactionTemplate(transactionManager);
		ratingRepository.deleteAll();
		imageRepository.deleteAll();
	}

	@Test
	void 평가가_없으면_랭킹은_비어_있다() throws Exception {
		newImage("평가없음");

		mockMvc.perform(get("/api/rankings"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void 평균_점수가_높은_순으로_나오고_동점이면_평가가_많은_쪽이_위다() throws Exception {
		Image first = newImage("일등");          // 5,5,5,5,5 → 5.00 (5명)
		Image fewer = newImage("동점_적음");      // 4,4,5,5,5 → 4.60 (5명)
		Image more = newImage("동점_많음");       // 합계 46 → 4.60 (10명)
		rate(first, 5, 5, 5, 5, 5);
		rate(fewer, 4, 4, 5, 5, 5);
		rate(more, 5, 5, 5, 5, 5, 5, 4, 4, 4, 4);

		mockMvc.perform(get("/api/rankings"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[0].rank").value(1))
				.andExpect(jsonPath("$[0].nickname").value("일등"))
				.andExpect(jsonPath("$[0].avgScore").value(5.0))
				.andExpect(jsonPath("$[0].ratingCount").value(5))
				.andExpect(jsonPath("$[1].rank").value(2))
				.andExpect(jsonPath("$[1].nickname").value("동점_많음"))
				.andExpect(jsonPath("$[1].avgScore").value(4.6))
				.andExpect(jsonPath("$[1].ratingCount").value(10))
				.andExpect(jsonPath("$[2].rank").value(3))
				.andExpect(jsonPath("$[2].nickname").value("동점_적음"))
				.andExpect(jsonPath("$[0].password").doesNotExist());
	}

	@Test
	void 최소_평가_수를_못_채운_사진과_삭제된_사진은_랭킹에_없다() throws Exception {
		Image enough = newImage("충분");
		Image notEnough = newImage("부족");       // 4명 (최소 5명)
		Image deleted = newImage("삭제됨");
		rate(enough, 3, 3, 3, 3, 3);
		rate(notEnough, 5, 5, 5, 5);
		rate(deleted, 5, 5, 5, 5, 5);
		transaction.executeWithoutResult(tx -> {
			Image target = imageRepository.findById(deleted.getId()).orElseThrow();
			target.deleteByOwner();
		});

		mockMvc.perform(get("/api/rankings"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].nickname").value("충분"));
	}

	@Test
	void 랭킹은_20위까지만_나온다() throws Exception {
		for (int i = 1; i <= 22; i++) {
			rate(newImage("참가자" + i), 4, 4, 4, 4, 4);
		}

		mockMvc.perform(get("/api/rankings"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(20))
				// 전부 동점이면 먼저 올린 사진이 위
				.andExpect(jsonPath("$[0].nickname").value("참가자1"))
				.andExpect(jsonPath("$[19].rank").value(20))
				.andExpect(jsonPath("$[19].nickname").value("참가자20"));
	}

	@Test
	void 평가를_반영하면_합계_개수_평균이_갱신된다() {
		Image image = newImage("집계확인");
		rate(image, 5, 4, 4);

		Image reloaded = imageRepository.findById(image.getId()).orElseThrow();
		assertThat(reloaded.getRatingSum()).isEqualTo(13);
		assertThat(reloaded.getRatingCount()).isEqualTo(3);
		assertThat(reloaded.getAvgScore()).isEqualByComparingTo("4.33");
	}

	@Test
	void 닉네임_상세_조회의_순위는_랭킹_목록과_일치한다() throws Exception {
		Image first = newImage("일등");
		Image fewer = newImage("동점_적음");
		Image more = newImage("동점_많음");
		rate(first, 5, 5, 5, 5, 5);
		rate(fewer, 4, 4, 5, 5, 5);
		rate(more, 5, 5, 5, 5, 5, 5, 4, 4, 4, 4);

		mockMvc.perform(get("/api/rankings/nickname/{nickname}", "일등"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.rank").value(1))
				.andExpect(jsonPath("$.nickname").value("일등"))
				.andExpect(jsonPath("$.avgScore").value(5.0))
				.andExpect(jsonPath("$.ratingCount").value(5))
				.andExpect(jsonPath("$.password").doesNotExist());
		mockMvc.perform(get("/api/rankings/nickname/{nickname}", "동점_많음"))
				.andExpect(jsonPath("$.rank").value(2));
		mockMvc.perform(get("/api/rankings/nickname/{nickname}", "동점_적음"))
				.andExpect(jsonPath("$.rank").value(3));
	}

	@Test
	void 전부_동점이어도_상세_조회의_순위는_목록과_같고_20위_밖도_계산된다() throws Exception {
		for (int i = 1; i <= 22; i++) {
			rate(newImage("참가자" + i), 4, 4, 4, 4, 4);
		}

		mockMvc.perform(get("/api/rankings/nickname/{nickname}", "참가자1"))
				.andExpect(jsonPath("$.rank").value(1));
		mockMvc.perform(get("/api/rankings/nickname/{nickname}", "참가자20"))
				.andExpect(jsonPath("$.rank").value(20));
		mockMvc.perform(get("/api/rankings/nickname/{nickname}", "참가자22"))
				.andExpect(jsonPath("$.rank").value(22));
	}

	@Test
	void 최소_평가_수를_못_채우면_순위가_비어_있다() throws Exception {
		Image notEnough = newImage("부족");
		rate(notEnough, 5, 5, 5, 5);

		mockMvc.perform(get("/api/rankings/nickname/{nickname}", "부족"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nickname").value("부족"))
				.andExpect(jsonPath("$.ratingCount").value(4))
				.andExpect(jsonPath("$.rank").isEmpty());
	}

	@Test
	void 없는_닉네임과_삭제된_사진은_상세_조회에서_404다() throws Exception {
		Image deleted = newImage("삭제됨");
		rate(deleted, 5, 5, 5, 5, 5);
		transaction.executeWithoutResult(tx ->
				imageRepository.findById(deleted.getId()).orElseThrow().deleteByOwner());

		mockMvc.perform(get("/api/rankings/nickname/{nickname}", "삭제됨"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
		mockMvc.perform(get("/api/rankings/nickname/{nickname}", "없는사람"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
	}

	// ---------- 랭킹 카드 ----------

	@Test
	void 비밀번호가_맞으면_카드에_넣을_값을_준다() throws Exception {
		Image owner = newImageWithPassword("카드주인", "1234");
		rate(owner, 5, 5, 5, 4, 4);                 // 4.60 → 4번 구간(상남자), 5명이라 순위 있음
		rate(newImage("더높은사람"), 5, 5, 5, 5, 5);  // 5.00 → 1위

		card("카드주인", "1234")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.rank").value(2))
				.andExpect(jsonPath("$.nickname").value("카드주인"))
				.andExpect(jsonPath("$.avgScore").value(4.6))
				.andExpect(jsonPath("$.ratingCount").value(5))
				.andExpect(jsonPath("$.imageUrl").isString())
				.andExpect(jsonPath("$.tier").value(4))
				.andExpect(jsonPath("$.tierName").value("상남자"))
				.andExpect(jsonPath("$.asOf").isString())
				.andExpect(jsonPath("$.password").doesNotExist());
	}

	@Test
	void 평가가_없어도_카드를_만들_수_있고_순위는_비어_있다() throws Exception {
		newImageWithPassword("새내기", "1234");

		card("새내기", "1234")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.rank").isEmpty())
				.andExpect(jsonPath("$.ratingCount").value(0))
				.andExpect(jsonPath("$.tier").value(0))
				.andExpect(jsonPath("$.tierName").value("입문"));
	}

	@Test
	void 점수_구간은_평균의_소수점을_버려서_정한다() throws Exception {
		rate(newImageWithPassword("일점대", "1234"), 1, 2);        // 1.50
		rate(newImageWithPassword("이점대", "1234"), 2, 3, 3);     // 2.67
		rate(newImageWithPassword("삼점대", "1234"), 4, 4, 4, 3);  // 3.75
		rate(newImageWithPassword("만점", "1234"), 5);             // 5.00

		card("일점대", "1234").andExpect(jsonPath("$.tier").value(1)).andExpect(jsonPath("$.tierName").value("헬린이"));
		card("이점대", "1234").andExpect(jsonPath("$.tier").value(2)).andExpect(jsonPath("$.tierName").value("쇠질 중"));
		card("삼점대", "1234").andExpect(jsonPath("$.tier").value(3)).andExpect(jsonPath("$.tierName").value("헬창"));
		card("만점", "1234").andExpect(jsonPath("$.tier").value(4)).andExpect(jsonPath("$.tierName").value("상남자"));
	}

	@Test
	void 비밀번호가_틀리거나_없는_닉네임이면_카드를_만들_수_없다() throws Exception {
		newImageWithPassword("카드주인", "1234");

		card("카드주인", "9999")
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("PASSWORD_MISMATCH"));
		card("없는사람", "1234")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
		mockMvc.perform(post("/api/rankings/card").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	private ResultActions card(String nickname, String password) throws Exception {
		String json = "{\"nickname\":\"" + nickname + "\",\"password\":\"" + password + "\"}";
		return mockMvc.perform(post("/api/rankings/card")
				.contentType(MediaType.APPLICATION_JSON)
				.characterEncoding("UTF-8")
				.content(json));
	}

	private Image newImageWithPassword(String nickname, String rawPassword) {
		return imageRepository.save(Image.create(
				nickname, passwordEncoder.encode(rawPassword), "http://localhost/files/" + nickname + ".jpg"));
	}

	private Image newImage(String nickname) {
		return imageRepository.save(Image.create(nickname, "encoded-password", "http://localhost/files/" + nickname + ".jpg"));
	}

	/** 수정 쿼리는 트랜잭션 안에서만 실행할 수 있다. */
	private void rate(Image image, int... scores) {
		transaction.executeWithoutResult(tx -> {
			for (int score : scores) {
				imageRepository.applyRating(image.getId(), score);
			}
		});
	}
}
