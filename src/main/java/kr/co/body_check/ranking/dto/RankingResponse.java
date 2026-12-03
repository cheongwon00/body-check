package kr.co.body_check.ranking.dto;

import java.math.BigDecimal;
import kr.co.body_check.image.domain.Image;

/**
 * 랭킹의 한 줄. 순위와 사진의 공개 정보를 담는다.
 *
 * @param rank 순위. 최소 평가 수를 채우지 못해 랭킹 대상이 아니면 null
 */
public record RankingResponse(
		Integer rank,
		Long id,
		String nickname,
		String imageUrl,
		BigDecimal avgScore,
		int ratingCount) {

	public static RankingResponse of(Integer rank, Image image) {
		return new RankingResponse(
				rank,
				image.getId(),
				image.getNickname(),
				image.getImageUrl(),
				image.getAvgScore(),
				image.getRatingCount());
	}
}
