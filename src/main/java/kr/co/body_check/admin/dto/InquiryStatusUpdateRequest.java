package kr.co.body_check.admin.dto;

import kr.co.body_check.inquiry.domain.InquiryStatus;

/**
 * 문의 상태 변경 요청. status 는 PENDING, DONE 중 하나.
 */
public record InquiryStatusUpdateRequest(InquiryStatus status) {
}
