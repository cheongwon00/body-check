package kr.co.body_check.ranking.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import kr.co.body_check.image.domain.Image;
import kr.co.body_check.ranking.domain.RankTier;

/**
 * 랭킹 카드를 그리는 데 필요한 값들. 카드 이미지 자체는 화면(브라우저)에서 그린다.
 *
 * @param rank     순위. 최소 평가 수를 채우지 못했으면 null → 화면은 "집계 중"으로 표시
 * @param imageUrl 본인이 올린 사진. 사용자가 "기본 이미지"를 고르면 화면은 tier 에 맞는 기본 이미지를 쓴다
 * @param tier     점수 구간 번호 (0~4). 기본 이미지 파일을 고르는 기준
 * @param tierName 구간 이름 (입문, 헬린이, 쇠질 중, 헬창, 상남자)
 * @param asOf     기준 날짜. 순위는 계속 바뀌므로 카드에 "언제 기준인지" 남긴다
 */
public record RankingCardResponse(
		Integer rank,
		String nickname,
		String imageUrl,
		BigDecimal avgScore,
		int ratingCount,
		int tier,
		String tierName,
		LocalDate asOf) {

	public static RankingCardResponse of(Integer rank, Image image, LocalDate asOf) {
		RankTier tier = RankTier.of(image.getAvgScore(), image.getRatingCount());
		return new RankingCardResponse(
				rank,
				image.getNickname(),
				image.getImageUrl(),
				image.getAvgScore(),
				image.getRatingCount(),
				tier.ordinal(),
				tier.getDisplayName(),
				asOf);
	}
}
