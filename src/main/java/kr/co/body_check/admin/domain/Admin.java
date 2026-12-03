package kr.co.body_check.admin.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.LocalDateTime;
import kr.co.body_check.global.entity.BaseCreatedEntity;

/**
 * 운영자 계정. 가입 기능은 없고, 서버가 켜질 때 환경 변수(.env)의 값으로 만든다 (AdminInitializer).
 */
@Entity
@Table(name = "admin")
public class Admin extends BaseCreatedEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "login_id", nullable = false, unique = true, length = 50)
	private String loginId;

	/** BCrypt 로 암호화한 값만 저장한다. */
	@Column(name = "password", nullable = false, length = 100)
	private String password;

	/** 연속으로 틀린 로그인 횟수. 성공하거나 잠기면 0으로 돌아간다. */
	@Column(name = "failed_login_count", nullable = false)
	private int failedLoginCount = 0;

	/** 이 시각까지 로그인을 받지 않는다. 잠겨 있지 않으면 null. */
	@Column(name = "locked_until")
	private LocalDateTime lockedUntil;

	protected Admin() {
		// JPA 용 기본 생성자
	}

	private Admin(String loginId, String encodedPassword) {
		this.loginId = loginId;
		this.password = encodedPassword;
	}

	public static Admin create(String loginId, String encodedPassword) {
		return new Admin(loginId, encodedPassword);
	}

	/** 지금 로그인이 잠겨 있는가. */
	public boolean isLocked(LocalDateTime now) {
		return lockedUntil != null && now.isBefore(lockedUntil);
	}

	/**
	 * 로그인 실패를 기록한다. 연속 실패가 maxFailures 에 닿으면 lockDuration 동안 잠근다.
	 */
	public void recordLoginFailure(LocalDateTime now, int maxFailures, Duration lockDuration) {
		this.failedLoginCount++;
		if (this.failedLoginCount >= maxFailures) {
			this.lockedUntil = now.plus(lockDuration);
			this.failedLoginCount = 0;
		}
	}

	/** 로그인 성공. 실패 기록과 잠금을 지운다. */
	public void recordLoginSuccess() {
		this.failedLoginCount = 0;
		this.lockedUntil = null;
	}

	public Long getId() {
		return id;
	}

	public String getLoginId() {
		return loginId;
	}

	public String getPassword() {
		return password;
	}

	public int getFailedLoginCount() {
		return failedLoginCount;
	}

	public LocalDateTime getLockedUntil() {
		return lockedUntil;
	}
}
