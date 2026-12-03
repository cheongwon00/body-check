package kr.co.body_check.admin.security;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 운영자 로그인 토큰(JWT)을 만들고 확인한다.
 *
 * 토큰에는 운영자 아이디와 만료 시각이 들어 있고, 서버만 아는 비밀 키로 서명한다.
 * 서명이 맞으면 "이 서버가 발급한 토큰"이라고 믿을 수 있어서, 서버가 로그인 상태를 따로 기억하지 않아도 된다.
 * 재발급(refresh) 토큰은 없다. 만료되면 다시 로그인한다.
 */
@Component
public class JwtProvider {

	private static final Logger log = LoggerFactory.getLogger(JwtProvider.class);
	/** HS256 서명에 필요한 비밀 키의 최소 길이 */
	private static final int MIN_SECRET_BYTES = 32;

	private final SecretKey key;
	private final Duration expiration;

	public JwtProvider(
			@Value("${app.jwt.secret:}") String secret,
			@Value("${app.jwt.expiration-hours:12}") long expirationHours) {
		this.key = Keys.hmacShaKeyFor(secretBytes(secret));
		this.expiration = Duration.ofHours(expirationHours);
	}

	private static byte[] secretBytes(String secret) {
		if (secret == null || secret.isBlank()) {
			// 개발 편의: 비밀 키를 정하지 않으면 서버가 켜질 때마다 새로 만든다.
			log.warn("JWT_SECRET 이 없어 임시 비밀 키를 만들었습니다. "
					+ "서버를 다시 켜면 이전 토큰은 모두 무효가 됩니다. 배포할 때는 JWT_SECRET 을 꼭 정하세요.");
			byte[] random = new byte[MIN_SECRET_BYTES];
			new SecureRandom().nextBytes(random);
			return random;
		}
		byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
		if (bytes.length < MIN_SECRET_BYTES) {
			throw new IllegalStateException("JWT_SECRET 은 32바이트(영문 32자) 이상이어야 합니다.");
		}
		return bytes;
	}

	/** 토큰을 만든다. 만료 시각은 expiresAt(now) 와 같다. */
	public String createToken(String loginId, Instant now) {
		return Jwts.builder()
				.subject(loginId)
				.issuedAt(Date.from(now))
				.expiration(Date.from(expiresAt(now)))
				.signWith(key)
				.compact();
	}

	public Instant expiresAt(Instant now) {
		return now.plus(expiration);
	}

	/**
	 * 토큰을 확인해 운영자 아이디를 꺼낸다.
	 * 서명이 틀렸거나, 만료됐거나, 형식이 깨졌으면 비어 있다.
	 */
	public Optional<String> parseLoginId(String token) {
		try {
			String loginId = Jwts.parser()
					.verifyWith(key)
					.build()
					.parseSignedClaims(token)
					.getPayload()
					.getSubject();
			return Optional.ofNullable(loginId).filter(value -> !value.isBlank());
		}
		catch (JwtException | IllegalArgumentException e) {
			return Optional.empty();
		}
	}
}
