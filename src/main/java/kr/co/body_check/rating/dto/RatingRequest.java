package kr.co.body_check.rating.dto;

/**
 * 점수 입력 요청. score 를 안 보낸 경우를 구분하려고 int 가 아닌 Integer 로 받는다.
 */
public record RatingRequest(Integer score) {
}
