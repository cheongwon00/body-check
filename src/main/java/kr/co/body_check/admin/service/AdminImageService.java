package kr.co.body_check.admin.service;

import java.time.LocalDateTime;
import kr.co.body_check.admin.domain.Admin;
import kr.co.body_check.admin.dto.AdminImageResponse;
import kr.co.body_check.global.dto.PageResponse;
import kr.co.body_check.global.exception.BusinessException;
import kr.co.body_check.global.exception.ErrorCode;
import kr.co.body_check.image.domain.Image;
import kr.co.body_check.image.domain.ImageStatus;
import kr.co.body_check.image.repository.ImageRepository;
import kr.co.body_check.image.storage.ImageStorage;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminImageService {

	/** 운영자 목록의 한 페이지 항목 수 */
	static final int PAGE_SIZE = 20;

	private final ImageRepository imageRepository;
	private final ImageStorage imageStorage;
	private final AdminAuthService adminAuthService;

	public AdminImageService(ImageRepository imageRepository, ImageStorage imageStorage,
			AdminAuthService adminAuthService) {
		this.imageRepository = imageRepository;
		this.imageStorage = imageStorage;
		this.adminAuthService = adminAuthService;
	}

	/**
	 * 상태별 사진 목록. 먼저 올라온 것부터 보여 준다 (처리 대기열이므로).
	 *
	 * @param page 페이지 번호 (0부터). 음수면 0으로 본다.
	 */
	@Transactional(readOnly = true)
	public PageResponse<AdminImageResponse> getList(ImageStatus status, int page) {
		// 등록 시각이 같은 사진끼리 순서가 흔들리지 않도록 id 를 두 번째 기준으로 둔다.
		Sort oldestFirst = Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"));
		Pageable pageable = PageRequest.of(Math.max(page, 0), PAGE_SIZE, oldestFirst);
		return PageResponse.from(imageRepository.findByStatus(status, pageable).map(AdminImageResponse::from));
	}

	/**
	 * 사진의 상태를 바꾼다.
	 *
	 * - 미처리 ↔ 승인: 양쪽으로 바꿀 수 있다.
	 * - 삭제: 미처리든 승인이든 지울 수 있고, 실제 사진 파일도 함께 지운다. 되돌릴 수 없다.
	 * - 이미 삭제된 사진(본인 삭제 포함)은 어떤 상태로도 바꿀 수 없다 (파일이 없으므로).
	 *
	 * 파일 삭제에 실패하면 예외가 나면서 상태 변경도 되돌려진다. 다시 시도하면 된다.
	 */
	@Transactional
	public AdminImageResponse changeStatus(Long imageId, ImageStatus target, String adminLoginId) {
		if (target == null) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		Image image = imageRepository.findById(imageId)
				.orElseThrow(() -> new BusinessException(ErrorCode.IMAGE_NOT_FOUND));
		if (image.isDeleted()) {
			throw new BusinessException(ErrorCode.IMAGE_ALREADY_DELETED);
		}

		Admin admin = adminAuthService.getByLoginId(adminLoginId);
		LocalDateTime now = LocalDateTime.now();
		switch (target) {
			case PENDING -> image.resetToPending();
			case APPROVED -> image.approve(admin, now);
			case DELETED -> {
				image.deleteByAdmin(admin, now);
				imageStorage.delete(image.getImageUrl());
			}
		}
		return AdminImageResponse.from(image);
	}
}
