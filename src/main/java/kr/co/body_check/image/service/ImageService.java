package kr.co.body_check.image.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;
import kr.co.body_check.global.exception.BusinessException;
import kr.co.body_check.global.exception.ErrorCode;
import kr.co.body_check.image.domain.Image;
import kr.co.body_check.image.dto.ImageUploadResponse;
import kr.co.body_check.image.processing.ImageProcessor;
import kr.co.body_check.image.repository.ImageRepository;
import kr.co.body_check.image.storage.ImageStorage;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ImageService {

	/** 한글, 영문, 숫자, 밑줄로 2~20자 */
	private static final Pattern NICKNAME = Pattern.compile("^[가-힣a-zA-Z0-9_]{2,20}$");
	private static final int PASSWORD_MIN = 4;
	private static final int PASSWORD_MAX = 50;
	/** BCrypt 가 받는 최대 길이 */
	private static final int PASSWORD_MAX_BYTES = 72;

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
