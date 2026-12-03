package kr.co.body_check.admin.controller;

import java.security.Principal;
import kr.co.body_check.admin.dto.AdminInquiryResponse;
import kr.co.body_check.admin.dto.InquiryStatusUpdateRequest;
import kr.co.body_check.admin.service.AdminInquiryService;
import kr.co.body_check.global.dto.PageResponse;
import kr.co.body_check.inquiry.domain.InquiryStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 운영자의 문의 관리. 모든 주소가 운영자 토큰을 요구한다 (SecurityConfig).
 */
@RestController
@RequestMapping("/api/admin/inquiries")
public class AdminInquiryController {

	private final AdminInquiryService adminInquiryService;

	public AdminInquiryController(AdminInquiryService adminInquiryService) {
		this.adminInquiryService = adminInquiryService;
	}

	/**
	 * 상태별 문의 목록 (먼저 들어온 순, 한 페이지 20개).
	 * 예: GET /api/admin/inquiries?status=PENDING&page=0  (status 를 빼면 미처리)
	 */
	@GetMapping
	public PageResponse<AdminInquiryResponse> getList(
			@RequestParam(name = "status", defaultValue = "PENDING") InquiryStatus status,
			@RequestParam(name = "page", defaultValue = "0") int page) {
		return adminInquiryService.getList(status, page);
	}

	/**
	 * 문의 처리 상태 변경.
	 * 예: PATCH /api/admin/inquiries/3/status  본문 {"status": "DONE"}
	 */
	@PatchMapping(value = "/{inquiryId}/status", consumes = MediaType.APPLICATION_JSON_VALUE)
	public AdminInquiryResponse changeStatus(@PathVariable("inquiryId") Long inquiryId,
			@RequestBody InquiryStatusUpdateRequest request, Principal principal) {
		return adminInquiryService.changeStatus(inquiryId, request.status(), principal.getName());
	}
}
