package kr.co.body_check.image.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import kr.co.body_check.image.domain.Image;

/**
 * 사진 한 장의 공개 정보. 비밀번호와 운영자 처리 정보(상태, 처리 일시)는 담지 않는다.
 */
public record ImageResponse(
		Long id,
		String nickname,
		String imageUrl,
		BigDecimal avgScore,
		int ratingCount,
		LocalDateTime createdAt) {

	public static ImageResponse from(Image image) {
		return new ImageResponse(
				image.getId(),
				image.getNickname(),
				image.getImageUrl(),
				image.getAvgScore(),
				image.getRatingCount(),
				image.getCreatedAt());
	}
}
