package kr.co.body_check.image.dto;

/**
 * 본인 사진 삭제 요청. 비밀번호가 주소나 로그에 남지 않도록 본문(JSON)으로 받는다.
 */
public record ImageDeleteRequest(String nickname, String password) {
}
