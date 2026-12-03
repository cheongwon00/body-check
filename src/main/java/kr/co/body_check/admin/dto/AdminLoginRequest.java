package kr.co.body_check.admin.dto;

/**
 * 운영자 로그인 요청.
 */
public record AdminLoginRequest(String loginId, String password) {
}
