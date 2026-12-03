package kr.co.body_check.admin.dto;

import java.time.LocalDateTime;
import kr.co.body_check.inquiry.domain.Inquiry;
import kr.co.body_check.inquiry.domain.InquiryStatus;

/**
 * 운영자 화면용 문의 정보.
 *
 * @param processedBy 처리한 운영자의 아이디. 미처리면 null
 */
public record AdminInquiryResponse(
		Long id,
		String content,
		InquiryStatus status,
		LocalDateTime createdAt,
		LocalDateTime processedAt,
		String processedBy) {

	public static AdminInquiryResponse from(Inquiry inquiry) {
		return new AdminInquiryResponse(
				inquiry.getId(),
				inquiry.getContent(),
				inquiry.getStatus(),
				inquiry.getCreatedAt(),
				inquiry.getProcessedAt(),
				inquiry.getProcessedBy() == null ? null : inquiry.getProcessedBy().getLoginId());
	}
}
