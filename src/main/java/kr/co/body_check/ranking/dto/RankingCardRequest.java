package kr.co.body_check.ranking.dto;

/**
 * 랭킹 카드 생성 요청. 본인만 만들 수 있도록 사진을 올릴 때 정한 비밀번호를 받는다.
 */
public record RankingCardRequest(String nickname, String password) {
}
