package kr.co.body_check.image.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import kr.co.body_check.global.dto.PageResponse;
import kr.co.body_check.global.exception.BusinessException;
import kr.co.body_check.global.exception.ErrorCode;
import kr.co.body_check.global.web.RaterKey;
import kr.co.body_check.image.domain.Image;
import kr.co.body_check.image.domain.ImageStatus;
import kr.co.body_check.image.dto.ImageResponse;
import kr.co.body_check.image.dto.ImageUploadResponse;
import kr.co.body_check.image.processing.ImageProcessor;
import kr.co.body_check.image.repository.ImageRepository;
import kr.co.body_check.image.storage.ImageStorage;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ImageService {

	/** 한글, 영문, 숫자, 밑줄로 2~20자 */
	private static final Pattern NICKNAME = Pattern.compile("^[가-힣a-zA-Z0-9_]{2,20}$");
	private static final int PASSWORD_MIN = 4;
	private static final int PASSWORD_MAX = 50;
	/** BCrypt 가 받는 최대 길이 */
	private static final int PASSWORD_MAX_BYTES = 72;
	/** 최신순 목록의 한 페이지 사진 수 */
	private static final int LIST_PAGE_SIZE = 6;
	/** 랜덤 조회에서 받는 제외 번호의 최대 개수. 넘으면 뒤쪽(최근 것)만 쓴다. */
	private static final int MAX_EXCLUDE_IDS = 50;

	private final ImageRepository imageRepository;
	private final ImageProcessor imageProcessor;
	private final ImageStorage imageStorage;
	private final PasswordEncoder passwordEncoder;

	public ImageService(ImageRepository imageRepository, ImageProcessor imageProcessor,
			ImageStorage imageStorage, PasswordEncoder passwordEncoder) {
		this.imageRepository = imageRepository;
		this.imageProcessor = imageProcessor;
		this.imageStorage = imageStorage;
		this.passwordEncoder = passwordEncoder;
	}

	/**
	 * 사진 업로드.
	 *
	 * 순서: 입력 검사 → 닉네임 중복 확인 → 사진 검사와 재가공 → 파일 저장 → DB 저장.
	 * 값싼 검사를 먼저 해서, 거절될 요청 때문에 파일이 쌓이지 않게 한다.
	 */
	public ImageUploadResponse upload(MultipartFile file, String rawNickname, String password) {
		String nickname = validateNickname(rawNickname);
		validatePassword(password);
		if (file == null || file.isEmpty()) {
			throw new BusinessException(ErrorCode.IMAGE_REQUIRED);
		}
		if (imageRepository.existsByNickname(nickname)) {
			throw new BusinessException(ErrorCode.NICKNAME_DUPLICATED);
		}

		byte[] processed = imageProcessor.process(readBytes(file));

		// 사용자가 보낸 파일 이름은 쓰지 않는다. 결과물은 항상 JPEG 이므로 확장자도 서버가 정한다.
		String fileName = UUID.randomUUID() + ".jpg";
		String imageUrl = imageStorage.upload(processed, fileName);

		try {
			Image saved = imageRepository.saveAndFlush(
					Image.create(nickname, passwordEncoder.encode(password), imageUrl));
			return ImageUploadResponse.from(saved);
		}
		catch (DataIntegrityViolationException e) {
			// 중복 확인과 저장 사이에 다른 요청이 같은 닉네임을 먼저 차지한 경우 (유니크 제약)
			imageStorage.delete(imageUrl);
			throw new BusinessException(ErrorCode.NICKNAME_DUPLICATED);
		}
		catch (RuntimeException e) {
			// DB 저장에 실패하면 방금 올린 파일이 주인 없이 남지 않도록 지운다.
			imageStorage.delete(imageUrl);
			throw e;
		}
	}

	/**
	 * 닉네임으로 사진 한 장을 조회한다. 삭제된 사진은 없는 것으로 본다.
	 */
	@Transactional(readOnly = true)
	public ImageResponse getByNickname(String rawNickname) {
		if (rawNickname == null || rawNickname.isBlank()) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		return imageRepository.findByNickname(rawNickname.trim())
				.filter(found -> !found.isDeleted())
				.map(ImageResponse::from)
				.orElseThrow(() -> new BusinessException(ErrorCode.IMAGE_NOT_FOUND));
	}

	/**
	 * 최신순 사진 목록. 삭제되지 않은 사진을 모두 보여 준다 (승인 전 포함).
	 *
	 * @param page 페이지 번호 (0부터). 음수면 0으로 본다.
	 */
	@Transactional(readOnly = true)
	public PageResponse<ImageResponse> getRecent(int page) {
		// 등록 시각이 같은 사진끼리 순서가 흔들리지 않도록 id 를 두 번째 기준으로 둔다.
		Sort newestFirst = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
		Pageable pageable = PageRequest.of(Math.max(page, 0), LIST_PAGE_SIZE, newestFirst);
		return PageResponse.from(
				imageRepository.findByStatusNot(ImageStatus.DELETED, pageable).map(ImageResponse::from));
	}

	/**
	 * 랜덤 평가용 사진 한 장을 고른다.
	 *
	 * @param rawRaterKey X-Rater-Key 헤더 값
	 * @param exclude     화면이 방금 넘긴 사진 번호들 ("12,35,40"). 없으면 null 또는 빈 문자열
	 * @return 더 보여 줄 사진이 없으면 비어 있다
	 */
	@Transactional(readOnly = true)
	public Optional<ImageResponse> getRandom(String rawRaterKey, String exclude) {
		String raterKey = RaterKey.validated(rawRaterKey);
		return imageRepository.findRandomUnrated(raterKey, parseExcludeIds(exclude))
				.map(ImageResponse::from);
	}

	/**
	 * "12,35,40" 을 번호 목록으로 바꾼다. 숫자가 아닌 값은 버리고, 너무 많으면 최근 것만 남긴다.
	 * 쿼리의 IN () 이 비지 않도록, 제외할 것이 없으면 존재하지 않는 번호 -1 을 넣는다.
	 */
	private List<Long> parseExcludeIds(String exclude) {
		List<Long> ids = new ArrayList<>();
		if (exclude != null && !exclude.isBlank()) {
			for (String part : exclude.split(",")) {
				try {
					ids.add(Long.parseLong(part.trim()));
				}
				catch (NumberFormatException ignored) {
					// 잘못된 값 하나 때문에 요청 전체를 거절하지 않는다.
				}
			}
		}
		if (ids.size() > MAX_EXCLUDE_IDS) {
			ids = new ArrayList<>(ids.subList(ids.size() - MAX_EXCLUDE_IDS, ids.size()));
		}
		if (ids.isEmpty()) {
			ids.add(-1L);
		}
		return ids;
	}

	/**
	 * 본인 사진 삭제. 닉네임과 비밀번호가 맞으면 상태를 DELETED 로 바꾸고 실제 사진 파일을 지운다.
	 * DB 의 행과 평가 기록은 남는다 (통계용, 닉네임 재사용 불가).
	 *
	 * 파일 삭제에 실패하면 예외가 나면서 상태 변경도 되돌려진다.
	 * "삭제됐다고 나오는데 사진은 계속 보이는" 상태를 만들지 않기 위해서다. 다시 시도하면 된다.
	 */
	@Transactional
	public void delete(String rawNickname, String password) {
		Image image = findOwned(rawNickname, password);
		image.deleteByOwner();
		imageStorage.delete(image.getImageUrl());
	}

	/**
	 * 닉네임과 비밀번호가 맞는 (삭제되지 않은) 사진을 찾는다. "본인 확인"이 필요한 기능이 함께 쓴다
	 * (사진 삭제, 랭킹 카드 생성).
	 *
	 * 비어 있으면 INVALID_INPUT, 사진이 없으면 IMAGE_NOT_FOUND, 비밀번호가 틀리면 PASSWORD_MISMATCH.
	 */
	@Transactional(readOnly = true)
	public Image findOwned(String rawNickname, String password) {
		if (rawNickname == null || rawNickname.isBlank() || password == null || password.isEmpty()) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}

		Image image = imageRepository.findByNickname(rawNickname.trim())
				.filter(found -> !found.isDeleted())
				.orElseThrow(() -> new BusinessException(ErrorCode.IMAGE_NOT_FOUND));

		// 72바이트를 넘는 값은 애초에 등록될 수 없으므로 비교할 필요 없이 불일치다.
		boolean matches = password.getBytes(StandardCharsets.UTF_8).length <= PASSWORD_MAX_BYTES
				&& passwordEncoder.matches(password, image.getPassword());
		if (!matches) {
			throw new BusinessException(ErrorCode.PASSWORD_MISMATCH);
		}
		return image;
	}

	private String validateNickname(String rawNickname) {
		String nickname = (rawNickname == null) ? "" : rawNickname.trim();
		if (!NICKNAME.matcher(nickname).matches()) {
			throw new BusinessException(ErrorCode.INVALID_NICKNAME);
		}
		return nickname;
	}

	private void validatePassword(String password) {
		if (password == null
				|| password.length() < PASSWORD_MIN
				|| password.length() > PASSWORD_MAX
				|| password.getBytes(StandardCharsets.UTF_8).length > PASSWORD_MAX_BYTES) {
			throw new BusinessException(ErrorCode.INVALID_PASSWORD);
		}
	}

	private byte[] readBytes(MultipartFile file) {
		try {
			return file.getBytes();
		}
		catch (IOException e) {
			throw new BusinessException(ErrorCode.INVALID_IMAGE);
		}
	}
}
