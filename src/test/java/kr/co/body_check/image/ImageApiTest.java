package kr.co.body_check.image;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import kr.co.body_check.image.domain.Image;
import kr.co.body_check.image.domain.ImageStatus;
import kr.co.body_check.image.repository.ImageRepository;
import kr.co.body_check.rating.domain.Rating;
import kr.co.body_check.rating.repository.RatingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * 이미지 API 전체 흐름 테스트: 업로드, 닉네임 조회, 목록, 랜덤 조회, 삭제.
 *
 * 실제 서버를 띄우지 않고 요청을 흉내 내며(MockMvc), DB 는 메모리 DB(H2)를 쓴다.
 * 사진 파일은 build/test-uploads 에 실제로 저장된다.
 *
 * 이 테스트로 확인하지 못하는 것:
 * - 업로드 용량 제한(10MB): 흉내 낸 요청에는 적용되지 않는다. 실제 서버에 큰 파일을 올려 확인한다.
 * - MySQL 고유 동작: H2 의 MySQL 호환 모드로 돌리므로, 실제 MySQL 에서도 한 번 확인한다.
 */
@SpringBootTest
@ActiveProfiles("test")
class ImageApiTest {

	private static final String PASSWORD = "1234";
	private static final String RATER_A = "11111111-1111-4111-8111-111111111111";
	private static final String RATER_B = "22222222-2222-4222-8222-222222222222";

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private ImageRepository imageRepository;

	@Autowired
	private RatingRepository ratingRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Value("${app.storage.local.dir}")
	private String storageDir;

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		// 보안 설정까지 적용한 상태로 요청한다 (공개 API 가 로그인 없이 열려 있는지도 함께 확인된다).
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		ratingRepository.deleteAll();
		imageRepository.deleteAll();
	}

	// ---------- 업로드 ----------

	@Test
	void 업로드하면_JPEG로_저장되고_비밀번호는_응답에_없다() throws Exception {
		String body = upload("몸짱", png(1600, 1200))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.nickname").value("몸짱"))
				.andExpect(jsonPath("$.password").doesNotExist())
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

		// 파일: 서버가 만든 이름(.jpg)으로 저장되고, 긴 변이 1080 으로 줄어 있다.
		String imageUrl = JsonPath.read(body, "$.imageUrl");
		assertThat(imageUrl).endsWith(".jpg").doesNotContain("photo");
		BufferedImage stored = ImageIO.read(storedFile(imageUrl).toFile());
		assertThat(stored.getWidth()).isEqualTo(1080);
		assertThat(stored.getHeight()).isEqualTo(810);

		// DB: 비밀번호는 암호화되어 있고, 상태는 PENDING 이다.
		Image saved = imageRepository.findByNickname("몸짱").orElseThrow();
		assertThat(saved.getPassword()).isNotEqualTo(PASSWORD);
		assertThat(passwordEncoder.matches(PASSWORD, saved.getPassword())).isTrue();
		assertThat(saved.getStatus()).isEqualTo(ImageStatus.PENDING);
	}

	@Test
	void 같은_닉네임으로는_다시_올릴_수_없다() throws Exception {
		upload("중복", png(100, 100)).andExpect(status().isCreated());

		upload("중복", png(100, 100))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("NICKNAME_DUPLICATED"));
	}

	@Test
	void 이미지가_아닌_파일은_거절한다() throws Exception {
		byte[] html = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
		upload("가짜1", html)
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("UNSUPPORTED_IMAGE_TYPE"));

		// 앞부분만 JPEG 처럼 꾸민 파일
		byte[] fakeJpeg = new byte[200];
		fakeJpeg[0] = (byte) 0xFF;
		fakeJpeg[1] = (byte) 0xD8;
		fakeJpeg[2] = (byte) 0xFF;
		upload("가짜2", fakeJpeg)
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_IMAGE"));

		assertThat(imageRepository.count()).isZero();
	}

	@Test
	void 닉네임_비밀번호_파일이_잘못되면_거절한다() throws Exception {
		upload("a", png(100, 100))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_NICKNAME"));

		upload("특수문자!!", png(100, 100))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_NICKNAME"));

		mockMvc.perform(multipart("/api/images")
						.file(new MockMultipartFile("image", "photo.png", "image/png", png(100, 100)))
						.param("nickname", "짧은비번")
						.param("password", "12"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_PASSWORD"));

		mockMvc.perform(multipart("/api/images")
						.param("nickname", "파일없음")
						.param("password", PASSWORD))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("IMAGE_REQUIRED"));
	}

	// ---------- 닉네임 조회 ----------

	@Test
	void 닉네임으로_조회한다() throws Exception {
		upload("조회대상", png(100, 100)).andExpect(status().isCreated());

		mockMvc.perform(get("/api/images/nickname/{nickname}", "조회대상"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nickname").value("조회대상"))
				.andExpect(jsonPath("$.ratingCount").value(0))
				.andExpect(jsonPath("$.imageUrl").isString())
				.andExpect(jsonPath("$.password").doesNotExist())
				.andExpect(jsonPath("$.status").doesNotExist());

		mockMvc.perform(get("/api/images/nickname/{nickname}", "없는사람"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
	}

	// ---------- 삭제 ----------

	@Test
	void 비밀번호가_틀리면_삭제되지_않는다() throws Exception {
		String imageUrl = uploadAndGetUrl("삭제대상");

		delete("삭제대상", "9999")
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("PASSWORD_MISMATCH"));

		assertThat(storedFile(imageUrl)).exists();
		assertThat(imageRepository.findByNickname("삭제대상").orElseThrow().isDeleted()).isFalse();
	}

	@Test
	void 삭제하면_파일은_지워지고_행은_DELETED로_남는다() throws Exception {
		String imageUrl = uploadAndGetUrl("삭제대상");

		delete("삭제대상", PASSWORD).andExpect(status().isNoContent());

		// 파일은 사라지고, DB 행은 상태만 바뀐 채 남는다.
		assertThat(storedFile(imageUrl)).doesNotExist();
		Image deleted = imageRepository.findByNickname("삭제대상").orElseThrow();
		assertThat(deleted.getStatus()).isEqualTo(ImageStatus.DELETED);

		// 삭제된 사진은 조회되지 않고, 다시 삭제할 수도 없고, 닉네임은 재사용할 수 없다.
		mockMvc.perform(get("/api/images/nickname/{nickname}", "삭제대상"))
				.andExpect(status().isNotFound());
		delete("삭제대상", PASSWORD)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
		upload("삭제대상", png(100, 100))
				.andExpect(status().isConflict());
	}

	@Test
	void 삭제_요청_본문이_비어_있으면_거절한다() throws Exception {
		mockMvc.perform(post("/api/images/delete").contentType(MediaType.APPLICATION_JSON))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));

		mockMvc.perform(post("/api/images/delete").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	// ---------- 목록 ----------

	@Test
	void 목록은_최신순으로_6장씩_나온다() throws Exception {
		for (int i = 1; i <= 7; i++) {
			upload("사진" + i, png(50, 50)).andExpect(status().isCreated());
		}

		mockMvc.perform(get("/api/images"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(6))
				.andExpect(jsonPath("$.content[0].nickname").value("사진7"))
				.andExpect(jsonPath("$.content[5].nickname").value("사진2"))
				.andExpect(jsonPath("$.page").value(0))
				.andExpect(jsonPath("$.size").value(6))
				.andExpect(jsonPath("$.totalElements").value(7))
				.andExpect(jsonPath("$.totalPages").value(2));

		mockMvc.perform(get("/api/images").param("page", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].nickname").value("사진1"));

		// 범위를 넘는 페이지는 오류가 아니라 빈 목록
		mockMvc.perform(get("/api/images").param("page", "9"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(0));

		mockMvc.perform(get("/api/images").param("page", "abc"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	@Test
	void 삭제된_사진은_목록에_나오지_않는다() throws Exception {
		upload("남는사진", png(50, 50)).andExpect(status().isCreated());
		upload("지울사진", png(50, 50)).andExpect(status().isCreated());
		delete("지울사진", PASSWORD).andExpect(status().isNoContent());

		mockMvc.perform(get("/api/images"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].nickname").value("남는사진"));
	}

	// ---------- 랜덤 조회 ----------

	@Test
	void 랜덤_조회에는_평가자_식별값이_필요하다() throws Exception {
		mockMvc.perform(get("/api/images/random"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_RATER_KEY"));

		mockMvc.perform(get("/api/images/random").header("X-Rater-Key", "not-a-uuid"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_RATER_KEY"));
	}

	@Test
	void 사진이_없으면_랜덤_조회는_204다() throws Exception {
		mockMvc.perform(get("/api/images/random").header("X-Rater-Key", RATER_A))
				.andExpect(status().isNoContent());
	}

	@Test
	void 랜덤_조회는_넘긴_사진을_제외한다() throws Exception {
		long first = uploadAndGetId("랜덤1");
		long second = uploadAndGetId("랜덤2");

		// first 를 제외하면 항상 second 가 나온다.
		mockMvc.perform(get("/api/images/random")
						.header("X-Rater-Key", RATER_A)
						.param("exclude", String.valueOf(first)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(second));

		// 둘 다 제외하면 보여 줄 사진이 없다. 숫자가 아닌 값은 무시된다.
		mockMvc.perform(get("/api/images/random")
						.header("X-Rater-Key", RATER_A)
						.param("exclude", first + ",abc," + second))
				.andExpect(status().isNoContent());
	}

	@Test
	void 랜덤_조회는_이미_평가한_사진과_삭제된_사진을_제외한다() throws Exception {
		long ratedId = uploadAndGetId("평가한사진");
		upload("삭제할사진", png(50, 50)).andExpect(status().isCreated());
		delete("삭제할사진", PASSWORD).andExpect(status().isNoContent());

		// 평가자 A 가 "평가한사진"을 평가했다고 기록한다 (평가 API 가 생기기 전이라 직접 저장).
		Image rated = imageRepository.findById(ratedId).orElseThrow();
		ratingRepository.save(Rating.create(rated, RATER_A, 5));

		// A 에게는 남은 사진이 없고, 평가하지 않은 B 에게는 나온다.
		mockMvc.perform(get("/api/images/random").header("X-Rater-Key", RATER_A))
				.andExpect(status().isNoContent());
		mockMvc.perform(get("/api/images/random").header("X-Rater-Key", RATER_B))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(ratedId));
	}

	// ---------- 도우미 ----------

	private ResultActions upload(String nickname, byte[] fileContent) throws Exception {
		return mockMvc.perform(multipart("/api/images")
				.file(new MockMultipartFile("image", "photo.png", "image/png", fileContent))
				.param("nickname", nickname)
				.param("password", PASSWORD));
	}

	private String uploadAndGetUrl(String nickname) throws Exception {
		String body = upload(nickname, png(100, 100))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
		return JsonPath.read(body, "$.imageUrl");
	}

	private long uploadAndGetId(String nickname) throws Exception {
		String body = upload(nickname, png(100, 100))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
		Number id = JsonPath.read(body, "$.id");
		return id.longValue();
	}

	private ResultActions delete(String nickname, String password) throws Exception {
		String json = "{\"nickname\":\"" + nickname + "\",\"password\":\"" + password + "\"}";
		return mockMvc.perform(post("/api/images/delete")
				.contentType(MediaType.APPLICATION_JSON)
				.characterEncoding("UTF-8")
				.content(json));
	}

	/** 응답의 사진 주소에서 파일 이름을 꺼내, 실제 저장된 파일 위치를 돌려준다. */
	private Path storedFile(String imageUrl) {
		String fileName = imageUrl.substring(imageUrl.lastIndexOf('/') + 1);
		return Path.of(storageDir).resolve(fileName);
	}

	private byte[] png(int width, int height) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", out);
		return out.toByteArray();
	}
}
