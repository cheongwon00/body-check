package kr.co.body_check.admin.dto;

import kr.co.body_check.image.domain.ImageStatus;

/**
 * 사진 상태 변경 요청. status 는 PENDING, APPROVED, DELETED 중 하나.
 */
public record ImageStatusUpdateRequest(ImageStatus status) {
}
