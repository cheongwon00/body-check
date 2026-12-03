package kr.co.body_check.admin.service;

import java.time.LocalDateTime;
import kr.co.body_check.admin.dto.AdminInquiryResponse;
import kr.co.body_check.global.dto.PageResponse;
import kr.co.body_check.global.exception.BusinessException;
import kr.co.body_check.global.exception.ErrorCode;
import kr.co.body_check.inquiry.domain.Inquiry;
import kr.co.body_check.inquiry.domain.InquiryStatus;
import kr.co.body_check.inquiry.repository.InquiryRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminInquiryService {

	/** 운영자 목록의 한 페이지 항목 수 */
	static final int PAGE_SIZE = 20;

	private final InquiryRepository inquiryRepository;
	private final AdminAuthService adminAuthService;

	public AdminInquiryService(InquiryRepository inquiryRepository, AdminAuthService adminAuthService) {
		this.inquiryRepository = inquiryRepository;
		this.adminAuthService = adminAuthService;
	}

	/**
	 * 상태별 문의 목록. 먼저 들어온 것부터 보여 준다.
	 *
	 * @param page 페이지 번호 (0부터). 음수면 0으로 본다.
	 */
	@Transactional(readOnly = true)
	public PageResponse<AdminInquiryResponse> getList(InquiryStatus status, int page) {
		Sort oldestFirst = Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"));
		Pageable pageable = PageRequest.of(Math.max(page, 0), PAGE_SIZE, oldestFirst);
		return PageResponse.from(
				inquiryRepository.findByStatus(status, pageable).map(AdminInquiryResponse::from));
	}

	/**
	 * 문의의 처리 상태를 바꾼다. 미처리 ↔ 처리 완료를 양쪽으로 바꿀 수 있다.
	 * 처리 완료로 바꾸면 누가 언제 처리했는지 남기고, 미처리로 되돌리면 그 기록을 지운다.
	 */
	@Transactional
	public AdminInquiryResponse changeStatus(Long inquiryId, InquiryStatus target, String adminLoginId) {
		if (target == null) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		Inquiry inquiry = inquiryRepository.findById(inquiryId)
				.orElseThrow(() -> new BusinessException(ErrorCode.INQUIRY_NOT_FOUND));

		switch (target) {
			case PENDING -> inquiry.reopen();
			case DONE -> inquiry.markDone(adminAuthService.getByLoginId(adminLoginId), LocalDateTime.now());
		}
		return AdminInquiryResponse.from(inquiry);
	}
}
