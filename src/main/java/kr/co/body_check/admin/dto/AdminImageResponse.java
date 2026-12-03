package kr.co.body_check.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import kr.co.body_check.image.domain.Image;
import kr.co.body_check.image.domain.ImageStatus;

/**
 * 운영자 화면용 사진 정보. 공개 정보에 상태와 처리 기록을 더한다. 비밀번호는 담지 않는다.
 *
 * @param reviewedBy 처리한 운영자의 아이디. 처리 전이거나 올린 사람이 직접 지운 사진이면 null
 */
public record AdminImageResponse(
		Long id,
		String nickname,
		String imageUrl,
		ImageStatus status,
		BigDecimal avgScore,
		int ratingCount,
		LocalDateTime createdAt,
		LocalDateTime reviewedAt,
		String reviewedBy) {

	public static AdminImageResponse from(Image image) {
		return new AdminImageResponse(
				image.getId(),
				image.getNickname(),
				image.getImageUrl(),
				image.getStatus(),
				image.getAvgScore(),
				image.getRatingCount(),
				image.getCreatedAt(),
				image.getReviewedAt(),
				image.getReviewedBy() == null ? null : image.getReviewedBy().getLoginId());
	}
}
