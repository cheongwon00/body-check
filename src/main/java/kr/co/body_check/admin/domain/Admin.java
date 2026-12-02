package kr.co.body_check.admin.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import kr.co.body_check.global.entity.BaseCreatedEntity;

/**
 * 운영자 계정. 가입 기능은 없고, 계정은 직접 넣어 둔다.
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

	public Long getId() {
		return id;
	}

	public String getLoginId() {
		return loginId;
	}

	public String getPassword() {
		return password;
	}
}
