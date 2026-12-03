package kr.co.body_check.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import javax.imageio.ImageIO;
import kr.co.body_check.admin.config.AdminInitializer;
import kr.co.body_check.admin.domain.Admin;
import kr.co.body_check.admin.repository.AdminRepository;
import kr.co.body_check.image.domain.Image;
import kr.co.body_check.image.domain.ImageStatus;
import kr.co.body_check.image.repository.ImageRepository;
import kr.co.body_check.inquiry.domain.Inquiry;
import kr.co.body_check.inquiry.domain.InquiryStatus;
import kr.co.body_check.inquiry.repository.InquiryRepository;
import kr.co.body_check.rating.repository.RatingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * 운영자 API 테스트: 로그인(JWT)과 잠금, 사진 목록과 상태 변경, 문의 목록과 상태 변경.
 *
 * 이 테스트로 확인하지 못하는 것:
 * - 토큰 만료(12시간): 시간을 기다릴 수 없어 확인하지 않는다.
 */
@SpringBootTest
@ActiveProfiles("test")
class AdminApiTest {

	private static final String LOGIN_ID = "test-admin";
	private static final String PASSWORD = "admin-pass-1234";

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private AdminRepository adminRepository;

	@Autowired
	private ImageRepository imageRepository;

	@Autowired
	private RatingRepository ratingRepository;

	@Autowired
	private InquiryRepository inquiryRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private AdminInitializer adminInitializer;

	@Value("${app.storage.local.dir}")
	private String storageDir;

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		// 사진과 문의가 운영자를 가리키므로(처리한 사람) 운영자를 가장 나중에 지운다.
		ratingRepository.deleteAll();
		imageRepository.deleteAll();
		inquiryRepository.deleteAll();
		adminRepository.deleteAll();
		adminRepository.save(Admin.create(LOGIN_ID, passwordEncoder.encode(PASSWORD)));
	}

	// ---------- 로그인 ----------

	@Test
	void 로그인하면_토큰을_받는다() throws Exception {
		login(LOGIN_ID, PASSWORD)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accessToken").isString())
				.andExpect(jsonPath("$.tokenType").value("Bearer"))
				.andExpect(jsonPath("$.expiresAt").isString())
				.andExpect(jsonPath("$.password").doesNotExist());
	}

	@Test
	void 아이디나_비밀번호가_틀리면_같은_오류로_거절한다() throws Exception {
		login(LOGIN_ID, "wrong-password")
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("ADMIN_LOGIN_FAILED"));
		login("nobody", PASSWORD)
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("ADMIN_LOGIN_FAILED"));
		login("", "")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	@Test
	void 다섯_번_연속_틀리면_잠기고_맞는_비밀번호도_받지_않는다() throws Exception {
		for (int i = 0; i < 5; i++) {
			login(LOGIN_ID, "wrong-password").andExpect(status().isUnauthorized());
		}

		login(LOGIN_ID, PASSWORD)
				.andExpect(status().isTooManyRequests())
				.andExpect(jsonPath("$.code").value("ADMIN_LOGIN_LOCKED"));

		// 잠금 시간이 지난 것처럼 만들면 다시 로그인된다.
		Admin admin = adminRepository.findByLoginId(LOGIN_ID).orElseThrow();
		assertThat(admin.getLockedUntil()).isAfter(LocalDateTime.now().plusMinutes(9));
		ReflectionTestUtils.setField(admin, "lockedUntil", LocalDateTime.now().minusSeconds(1));
		adminRepository.save(admin);

		login(LOGIN_ID, PASSWORD).andExpect(status().isOk());
		assertThat(adminRepository.findByLoginId(LOGIN_ID).orElseThrow().getLockedUntil()).isNull();
	}

	@Test
	void 중간에_로그인에_성공하면_실패_횟수가_지워진다() throws Exception {
		for (int i = 0; i < 4; i++) {
			login(LOGIN_ID, "wrong-password").andExpect(status().isUnauthorized());
		}
		login(LOGIN_ID, PASSWORD).andExpect(status().isOk());
		for (int i = 0; i < 4; i++) {
			login(LOGIN_ID, "wrong-password").andExpect(status().isUnauthorized());
		}

		// 연속 5회가 아니므로 잠기지 않는다.
		login(LOGIN_ID, PASSWORD).andExpect(status().isOk());
	}

	// ---------- 토큰 확인 ----------

	@Test
	void 토큰이_없거나_틀리면_운영자_API를_쓸_수_없다() throws Exception {
		mockMvc.perform(get("/api/admin/images"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		mockMvc.perform(get("/api/admin/inquiries").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-token"))
				.andExpect(status().isUnauthorized());

		// 서명 부분(마지막 점 뒤)의 첫 글자를 바꿔 서명이 맞지 않게 만든 토큰
		String token = token();
		int signatureStart = token.lastIndexOf('.') + 1;
		char replaced = (token.charAt(signatureStart) == 'A') ? 'B' : 'A';
		String tampered = token.substring(0, signatureStart) + replaced + token.substring(signatureStart + 1);
		mockMvc.perform(get("/api/admin/images").header(HttpHeaders.AUTHORIZATION, "Bearer " + tampered))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/api/admin/images").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
				.andExpect(status().isOk());
	}

	@Test
	void 공개_API는_토큰이_없어도_틀려도_그대로_쓸_수_있다() throws Exception {
		mockMvc.perform(get("/api/images")).andExpect(status().isOk());
		mockMvc.perform(get("/api/images").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-token"))
				.andExpect(status().isOk());
	}

	// ---------- 사진 ----------

	@Test
	void 사진_목록은_기본이_미처리이고_먼저_올라온_순이다() throws Exception {
		long first = upload("첫번째");
		long second = upload("두번째");
		long third = upload("세번째");
		changeImageStatus(second, "APPROVED").andExpect(status().isOk());

		mockMvc.perform(get("/api/admin/images").header(HttpHeaders.AUTHORIZATION, bearer()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.size").value(20))
				.andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.content[0].id").value((int) first))
				.andExpect(jsonPath("$.content[0].status").value("PENDING"))
				.andExpect(jsonPath("$.content[0].nickname").value("첫번째"))
				.andExpect(jsonPath("$.content[0].password").doesNotExist())
				.andExpect(jsonPath("$.content[1].id").value((int) third));

		mockMvc.perform(get("/api/admin/images").param("status", "APPROVED")
						.header(HttpHeaders.AUTHORIZATION, bearer()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].id").value((int) second))
				.andExpect(jsonPath("$.content[0].reviewedBy").value(LOGIN_ID));

		mockMvc.perform(get("/api/admin/images").param("status", "NOPE")
						.header(HttpHeaders.AUTHORIZATION, bearer()))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	@Test
	void 승인하고_다시_미처리로_되돌릴_수_있다() throws Exception {
		long id = upload("승인대상");

		changeImageStatus(id, "APPROVED")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("APPROVED"))
				.andExpect(jsonPath("$.reviewedBy").value(LOGIN_ID))
				.andExpect(jsonPath("$.reviewedAt").isString());

		changeImageStatus(id, "PENDING")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PENDING"))
				.andExpect(jsonPath("$.reviewedBy").doesNotExist())
				.andExpect(jsonPath("$.reviewedAt").doesNotExist());

		assertThat(imageRepository.findById(id).orElseThrow().getStatus()).isEqualTo(ImageStatus.PENDING);
	}

	@Test
	void 삭제하면_파일도_지워지고_되돌릴_수_없다() throws Exception {
		long pendingId = upload("미처리삭제");
		long approvedId = upload("승인후삭제");
		changeImageStatus(approvedId, "APPROVED").andExpect(status().isOk());
		Path pendingFile = storedFile(imageRepository.findById(pendingId).orElseThrow().getImageUrl());
		Path approvedFile = storedFile(imageRepository.findById(approvedId).orElseThrow().getImageUrl());
		assertThat(Files.exists(pendingFile)).isTrue();

		// 미처리 사진도, 승인된 사진도 지울 수 있다.
		changeImageStatus(pendingId, "DELETED")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("DELETED"))
				.andExpect(jsonPath("$.reviewedBy").value(LOGIN_ID));
		changeImageStatus(approvedId, "DELETED").andExpect(status().isOk());

		assertThat(Files.exists(pendingFile)).isFalse();
		assertThat(Files.exists(approvedFile)).isFalse();
		// 사용자 화면에서 사라진다. DB 의 행은 남는다.
		mockMvc.perform(get("/api/images/nickname/미처리삭제")).andExpect(status().isNotFound());
		assertThat(imageRepository.count()).isEqualTo(2);

		// 삭제된 사진은 어떤 상태로도 바꿀 수 없다.
		for (String target : new String[] {"PENDING", "APPROVED", "DELETED"}) {
			changeImageStatus(pendingId, target)
					.andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("IMAGE_ALREADY_DELETED"));
		}
	}

	@Test
	void 사진_상태_변경의_잘못된_요청을_거절한다() throws Exception {
		long id = upload("잘못된요청");

		changeImageStatus(999_999L, "APPROVED")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
		changeImageStatus(id, "NOPE")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		mockMvc.perform(patch("/api/admin/images/" + id + "/status")
						.header(HttpHeaders.AUTHORIZATION, bearer())
						.contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		// 토큰 없이는 바꿀 수 없다.
		mockMvc.perform(patch("/api/admin/images/" + id + "/status")
						.contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DELETED\"}"))
				.andExpect(status().isUnauthorized());

		Image untouched = imageRepository.findById(id).orElseThrow();
		assertThat(untouched.getStatus()).isEqualTo(ImageStatus.PENDING);
	}

	// ---------- 문의 ----------

	@Test
	void 문의_목록은_기본이_미처리이고_먼저_들어온_순이다() throws Exception {
		long first = inquiryRepository.save(Inquiry.create("첫 문의")).getId();
		long second = inquiryRepository.save(Inquiry.create("둘째 문의")).getId();
		long third = inquiryRepository.save(Inquiry.create("셋째 문의")).getId();
		changeInquiryStatus(second, "DONE").andExpect(status().isOk());

		mockMvc.perform(get("/api/admin/inquiries").header(HttpHeaders.AUTHORIZATION, bearer()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.size").value(20))
				.andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.content[0].id").value((int) first))
				.andExpect(jsonPath("$.content[0].content").value("첫 문의"))
				.andExpect(jsonPath("$.content[0].status").value("PENDING"))
				.andExpect(jsonPath("$.content[1].id").value((int) third));

		mockMvc.perform(get("/api/admin/inquiries").param("status", "DONE")
						.header(HttpHeaders.AUTHORIZATION, bearer()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].id").value((int) second))
				.andExpect(jsonPath("$.content[0].processedBy").value(LOGIN_ID));
	}

	@Test
	void 문의를_처리_완료로_바꾸고_다시_미처리로_되돌릴_수_있다() throws Exception {
		long id = inquiryRepository.save(Inquiry.create("처리할 문의")).getId();

		changeInquiryStatus(id, "DONE")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("DONE"))
				.andExpect(jsonPath("$.processedBy").value(LOGIN_ID))
				.andExpect(jsonPath("$.processedAt").isString());

		changeInquiryStatus(id, "PENDING")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PENDING"))
				.andExpect(jsonPath("$.processedBy").doesNotExist())
				.andExpect(jsonPath("$.processedAt").doesNotExist());

		assertThat(inquiryRepository.findById(id).orElseThrow().getStatus()).isEqualTo(InquiryStatus.PENDING);

		changeInquiryStatus(999_999L, "DONE")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("INQUIRY_NOT_FOUND"));
		changeInquiryStatus(id, "NOPE")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	// ---------- 첫 운영자 계정 ----------

	@Test
	void 첫_운영자_계정은_없을_때만_만든다() throws Exception {
		assertThat(adminInitializer.createIfAbsent("new-admin", "first-password")).isTrue();
		// 같은 아이디로 다시 부르면 만들지 않고, 비밀번호도 바뀌지 않는다.
		assertThat(adminInitializer.createIfAbsent("new-admin", "second-password")).isFalse();
		// 값이 비어 있으면 만들지 않는다.
		assertThat(adminInitializer.createIfAbsent("", "")).isFalse();

		assertThat(adminRepository.count()).isEqualTo(2);
		login("new-admin", "first-password").andExpect(status().isOk());
		login("new-admin", "second-password").andExpect(status().isUnauthorized());
	}

	// ---------- 도우미 ----------

	private ResultActions login(String loginId, String password) throws Exception {
		return mockMvc.perform(post("/api/admin/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"loginId\":\"" + loginId + "\",\"password\":\"" + password + "\"}"));
	}

	private String token() throws Exception {
		String body = login(LOGIN_ID, PASSWORD)
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
		return JsonPath.read(body, "$.accessToken");
	}

	private String bearer() throws Exception {
		return "Bearer " + token();
	}

	private ResultActions changeImageStatus(long imageId, String status) throws Exception {
		return mockMvc.perform(patch("/api/admin/images/" + imageId + "/status")
				.header(HttpHeaders.AUTHORIZATION, bearer())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"" + status + "\"}"));
	}

	private ResultActions changeInquiryStatus(long inquiryId, String status) throws Exception {
		return mockMvc.perform(patch("/api/admin/inquiries/" + inquiryId + "/status")
				.header(HttpHeaders.AUTHORIZATION, bearer())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"" + status + "\"}"));
	}

	/** 공개 업로드 API 로 사진을 올리고 번호를 돌려준다 (실제 파일이 저장된다). */
	private long upload(String nickname) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB), "png", out);
		String body = mockMvc.perform(multipart("/api/images")
						.file(new MockMultipartFile("image", "photo.png", "image/png", out.toByteArray()))
						.param("nickname", nickname)
						.param("password", "1234"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
		Number id = JsonPath.read(body, "$.id");
		return id.longValue();
	}

	private Path storedFile(String imageUrl) {
		String fileName = imageUrl.substring(imageUrl.lastIndexOf('/') + 1);
		return Path.of(storageDir).resolve(fileName);
	}
}
