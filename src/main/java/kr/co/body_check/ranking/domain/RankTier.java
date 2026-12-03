package kr.co.body_check.ranking.domain;

import java.math.BigDecimal;

/**
 * 평균 점수 구간. 랭킹 카드의 기본 이미지와 구간 이름을 정한다.
 * 순서(ordinal)가 곧 구간 번호(0~4)이므로 순서를 바꾸면 안 된다.
 *
 * 점수는 1~5점만 줄 수 있어 평균이 1.00 미만일 수 없다. 그래서 0번 구간은 "아직 평가가 없는 사진" 전용이다.
 */
public enum RankTier {

	/** 평가 대기 (평가 0개) */
	BEGINNER("입문"),
	/** 1.00 ~ 1.99 */
	ROOKIE("헬린이"),
	/** 2.00 ~ 2.99 */
	LIFTING("쇠질 중"),
	/** 3.00 ~ 3.99 */
	GYM_RAT("헬창"),
	/** 4.00 ~ 5.00 */
	ALPHA("상남자");

	private final String displayName;

	RankTier(String displayName) {
		this.displayName = displayName;
	}

	public String getDisplayName() {
		return displayName;
	}

	public static RankTier of(BigDecimal avgScore, int ratingCount) {
		if (ratingCount <= 0 || avgScore == null) {
			return BEGINNER;
		}
		int floor = avgScore.intValue(); // 소수점 버림: 3.99 → 3
		int index = Math.max(1, Math.min(4, floor));
		return values()[index];
	}
}
