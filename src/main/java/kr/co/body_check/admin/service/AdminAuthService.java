package kr.co.body_check.admin.service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import kr.co.body_check.admin.domain.Admin;
import kr.co.body_check.admin.dto.AdminLoginResponse;
import kr.co.body_check.admin.repository.AdminRepository;
import kr.co.body_check.admin.security.JwtProvider;
import kr.co.body_check.global.exception.BusinessException;
import kr.co.body_check.global.exception.ErrorCode;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AdminAuthService {

	/** 연속으로 이만큼 틀리면 잠근다. */
	static final int MAX_LOGIN_FAILURES = 5;
	/** 잠그는 시간 */
	static final Duration LOCK_DURATION = Duration.ofMinutes(10);
	/** BCrypt 가 받는 최대 길이 */
	private static final int PASSWORD_MAX_BYTES = 72;

	private final AdminRepository adminRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtProvider jwtProvider;

	public AdminAuthService(AdminRepository adminRepository, PasswordEncoder passwordEncoder,
			JwtProvider jwtProvider) {
		this.adminRepository = adminRepository;
		this.passwordEncoder = passwordEncoder;
		this.jwtProvider = jwtProvider;
	}

	/**
	 * 운영자 로그인. 성공하면 토큰을 돌려준다.
	 *
	 * - 아이디가 없는 경우와 비밀번호가 틀린 경우를 구분하지 않는다 (어떤 아이디가 있는지 알려 주지 않기 위해).
	 * - 5회 연속 틀리면 10분 동안 잠근다. 잠긴 동안에는 맞는 비밀번호도 받지 않는다.
	 *
	 * 일부러 @Transactional 을 붙이지 않았다. 실패 횟수를 저장한 뒤 예외를 던지는데,
	 * 한 트랜잭션으로 묶으면 예외 때문에 방금 저장한 횟수까지 되돌려지기 때문이다.
	 */
	public AdminLoginResponse login(String rawLoginId, String password) {
		if (rawLoginId == null || rawLoginId.isBlank() || password == null || password.isEmpty()) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}

		Admin admin = adminRepository.findByLoginId(rawLoginId.trim())
				.orElseThrow(() -> new BusinessException(ErrorCode.ADMIN_LOGIN_FAILED));

		LocalDateTime now = LocalDateTime.now();
		if (admin.isLocked(now)) {
			throw new BusinessException(ErrorCode.ADMIN_LOGIN_LOCKED);
		}

		boolean matches = password.getBytes(StandardCharsets.UTF_8).length <= PASSWORD_MAX_BYTES
				&& passwordEncoder.matches(password, admin.getPassword());
		if (!matches) {
			admin.recordLoginFailure(now, MAX_LOGIN_FAILURES, LOCK_DURATION);
			adminRepository.save(admin);
			throw new BusinessException(ErrorCode.ADMIN_LOGIN_FAILED);
		}

		admin.recordLoginSuccess();
		adminRepository.save(admin);

		Instant issuedAt = Instant.now();
		return new AdminLoginResponse(
				jwtProvider.createToken(admin.getLoginId(), issuedAt),
				"Bearer",
				jwtProvider.expiresAt(issuedAt));
	}

	/**
	 * 토큰에 적힌 아이디로 운영자를 찾는다. 처리 기록(누가 처리했는지)을 남길 때 쓴다.
	 * 토큰은 유효한데 계정이 사라진 경우는 로그인하지 않은 것으로 본다.
	 */
	public Admin getByLoginId(String loginId) {
		return adminRepository.findByLoginId(loginId)
				.orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
	}
}
