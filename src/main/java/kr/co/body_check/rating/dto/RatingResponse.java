package kr.co.body_check.rating.dto;

import java.math.BigDecimal;

/**
 * 평가 결과. 화면이 평가 직후 "지금 평균은 몇 점"을 바로 보여 줄 수 있도록 갱신된 값을 함께 준다.
 *
 * @param imageId     평가한 사진
 * @param score       내가 준 점수
 * @param avgScore    내 점수가 반영된 평균
 * @param ratingCount 내 평가가 포함된 평가 수
 */
public record RatingResponse(Long imageId, int score, BigDecimal avgScore, int ratingCount) {
}
