package kr.co.body_check.admin.dto;

import java.time.Instant;

/**
 * 운영자 로그인 결과.
 *
 * @param accessToken 이후 요청의 Authorization 헤더에 "Bearer " 를 붙여 보낸다
 * @param tokenType   항상 "Bearer"
 * @param expiresAt   토큰 만료 시각 (UTC). 지나면 다시 로그인한다
 */
public record AdminLoginResponse(String accessToken, String tokenType, Instant expiresAt) {
}
