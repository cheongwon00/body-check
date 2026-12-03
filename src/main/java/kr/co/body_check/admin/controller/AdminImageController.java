package kr.co.body_check.admin.controller;

import java.security.Principal;
import kr.co.body_check.admin.dto.AdminImageResponse;
import kr.co.body_check.admin.dto.ImageStatusUpdateRequest;
import kr.co.body_check.admin.service.AdminImageService;
import kr.co.body_check.global.dto.PageResponse;
import kr.co.body_check.image.domain.ImageStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 운영자의 사진 관리. 모든 주소가 운영자 토큰을 요구한다 (SecurityConfig).
 */
@RestController
@RequestMapping("/api/admin/images")
public class AdminImageController {

	private final AdminImageService adminImageService;

	public AdminImageController(AdminImageService adminImageService) {
		this.adminImageService = adminImageService;
	}

	/**
	 * 상태별 사진 목록 (먼저 올라온 순, 한 페이지 20장).
	 * 예: GET /api/admin/images?status=PENDING&page=0  (status 를 빼면 미처리)
	 */
	@GetMapping
	public PageResponse<AdminImageResponse> getList(
			@RequestParam(name = "status", defaultValue = "PENDING") ImageStatus status,
			@RequestParam(name = "page", defaultValue = "0") int page) {
		return adminImageService.getList(status, page);
	}

	/**
	 * 사진 상태 변경 (승인, 승인 취소, 삭제).
	 * 예: PATCH /api/admin/images/12/status  본문 {"status": "APPROVED"}
	 *
	 * @param principal 토큰으로 확인된 운영자. 이름이 운영자 아이디다
	 */
	@PatchMapping(value = "/{imageId}/status", consumes = MediaType.APPLICATION_JSON_VALUE)
	public AdminImageResponse changeStatus(@PathVariable("imageId") Long imageId,
			@RequestBody ImageStatusUpdateRequest request, Principal principal) {
		return adminImageService.changeStatus(imageId, request.status(), principal.getName());
	}
}
