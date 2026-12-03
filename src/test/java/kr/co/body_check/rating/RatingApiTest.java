package kr.co.body_check.rating;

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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

/**
 * 평가 API 테스트. 평가가 랜덤 조회와 랭킹에 반영되는 흐름까지 함께 확인한다.
 */
@SpringBootTest
@ActiveProfiles("test")
class RatingApiTest {

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private ImageRepository imageRepository;

	@Autowired
	private RatingRepository ratingRepository;

	@Autowired
	private PlatformTransactionManager transactionManager;

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		ratingRepository.deleteAll();
		imageRepository.deleteAll();
	}

	@Test
	void 평가하면_기록이_남고_갱신된_평균과_평가_수를_돌려준다() throws Exception {
		Image image = newImage("평가대상");

		rate(image.getId(), rater(1), 4)
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.imageId").value(image.getId().intValue()))
				.andExpect(jsonPath("$.score").value(4))
				.andExpect(jsonPath("$.avgScore").value(4.0))
				.andExpect(jsonPath("$.ratingCount").value(1));

		rate(image.getId(), rater(2), 5)
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.avgScore").value(4.5))
				.andExpect(jsonPath("$.ratingCount").value(2));

		// 원본 기록 2건, 집계 값(합계 9, 개수 2, 평균 4.50)
		assertThat(ratingRepository.count()).isEqualTo(2);
		Image reloaded = imageRepository.findById(image.getId()).orElseThrow();
		assertThat(reloaded.getRatingSum()).isEqualTo(9);
		assertThat(reloaded.getRatingCount()).isEqualTo(2);
		assertThat(reloaded.getAvgScore()).isEqualByComparingTo("4.50");
	}

	@Test
	void 같은_평가자는_한_사진을_두_번_평가할_수_없다() throws Exception {
		Image image = newImage("평가대상");
		rate(image.getId(), rater(1), 5).andExpect(status().isCreated());

		rate(image.getId(), rater(1), 1)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ALREADY_RATED"));
		// 대문자로 바꿔 보내도 같은 평가자로 본다.
		rate(image.getId(), rater(1).toUpperCase(), 1)
				.andExpect(status().isConflict());

		// 두 번째 시도는 집계에 반영되지 않는다.
		Image reloaded = imageRepository.findById(image.getId()).orElseThrow();
		assertThat(reloaded.getRatingCount()).isEqualTo(1);
		assertThat(reloaded.getAvgScore()).isEqualByComparingTo("5.00");
		assertThat(ratingRepository.count()).isEqualTo(1);
	}

	@Test
	void 같은_평가자도_다른_사진은_평가할_수_있다() throws Exception {
		Image first = newImage("사진1");
		Image second = newImage("사진2");

		rate(first.getId(), rater(1), 3).andExpect(status().isCreated());
		rate(second.getId(), rater(1), 5).andExpect(status().isCreated());
	}

	@Test
	void 점수는_1에서_5_사이여야_한다() throws Exception {
		Image image = newImage("평가대상");

		rate(image.getId(), rater(1), 0)
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_SCORE"));
		rate(image.getId(), rater(1), 6)
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_SCORE"));
		mockMvc.perform(post("/api/images/{id}/ratings", image.getId())
						.header("X-Rater-Key", rater(1))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_SCORE"));

		assertThat(ratingRepository.count()).isZero();
	}

	@Test
	void 평가자_식별값이_없으면_평가할_수_없다() throws Exception {
		Image image = newImage("평가대상");

		mockMvc.perform(post("/api/images/{id}/ratings", image.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"score\":5}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_RATER_KEY"));
	}

	@Test
	void 없는_사진과_삭제된_사진은_평가할_수_없다() throws Exception {
		Image deleted = newImage("삭제됨");
		new TransactionTemplate(transactionManager).executeWithoutResult(tx ->
				imageRepository.findById(deleted.getId()).orElseThrow().deleteByOwner());

		rate(deleted.getId(), rater(1), 5)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
		rate(999_999L, rater(1), 5)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
	}

	@Test
	void 평가한_사진은_랜덤_조회에_다시_나오지_않는다() throws Exception {
		Image image = newImage("하나뿐인사진");

		mockMvc.perform(get("/api/images/random").header("X-Rater-Key", rater(1)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(image.getId().intValue()));

		rate(image.getId(), rater(1), 4).andExpect(status().isCreated());

		mockMvc.perform(get("/api/images/random").header("X-Rater-Key", rater(1)))
				.andExpect(status().isNoContent());
	}

	@Test
	void 다섯_명이_평가하면_랭킹에_오른다() throws Exception {
		Image image = newImage("랭킹도전");

		for (int i = 1; i <= 4; i++) {
			rate(image.getId(), rater(i), 5).andExpect(status().isCreated());
		}
		mockMvc.perform(get("/api/rankings"))
				.andExpect(jsonPath("$.length()").value(0));

		rate(image.getId(), rater(5), 4).andExpect(status().isCreated());
		mockMvc.perform(get("/api/rankings"))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].rank").value(1))
				.andExpect(jsonPath("$[0].nickname").value("랭킹도전"))
				.andExpect(jsonPath("$[0].avgScore").value(4.8))
				.andExpect(jsonPath("$[0].ratingCount").value(5));
	}

	private ResultActions rate(Long imageId, String raterKey, int score) throws Exception {
		return mockMvc.perform(post("/api/images/{id}/ratings", imageId)
				.header("X-Rater-Key", raterKey)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"score\":" + score + "}"));
	}

	/** 번호마다 다른 평가자 식별값(UUID 형식)을 만든다. */
	private String rater(int n) {
		return String.format("aaaaaaaa-0000-4000-8000-%012d", n);
	}

	private Image newImage(String nickname) {
		return imageRepository.save(Image.create(nickname, "encoded-password", "http://localhost/files/" + nickname + ".jpg"));
	}
}
