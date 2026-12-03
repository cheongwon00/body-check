package kr.co.body_check.admin.config;

import java.nio.charset.StandardCharsets;
import kr.co.body_check.admin.domain.Admin;
import kr.co.body_check.admin.repository.AdminRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 서버가 켜질 때 첫 운영자 계정을 만든다.
 *
 * .env 의 ADMIN_LOGIN_ID, ADMIN_PASSWORD 값을 쓰고, 그 아이디의 계정이 없을 때만 만든다.
 * 이미 있으면 아무것도 하지 않는다 (.env 의 비밀번호를 나중에 바꿔도 기존 계정은 그대로다).
 */
@Component
public class AdminInitializer implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);
	/** BCrypt 가 받는 최대 길이 */
	private static final int PASSWORD_MAX_BYTES = 72;

	private final AdminRepository adminRepository;
	private final PasswordEncoder passwordEncoder;
	private final String loginId;
	private final String password;

	public AdminInitializer(AdminRepository adminRepository, PasswordEncoder passwordEncoder,
			@Value("${app.admin.login-id:}") String loginId,
			@Value("${app.admin.password:}") String password) {
		this.adminRepository = adminRepository;
		this.passwordEncoder = passwordEncoder;
		this.loginId = loginId;
		this.password = password;
	}

	@Override
	public void run(ApplicationArguments args) {
		createIfAbsent(loginId, password);
	}

	/**
	 * @return 계정을 새로 만들었으면 true
	 */
	public boolean createIfAbsent(String rawLoginId, String rawPassword) {
		String id = (rawLoginId == null) ? "" : rawLoginId.trim();
		if (id.isEmpty() || rawPassword == null || rawPassword.isEmpty()) {
			log.info("ADMIN_LOGIN_ID / ADMIN_PASSWORD 가 없어 운영자 계정을 만들지 않았습니다.");
			return false;
		}
		if (id.length() > 50 || rawPassword.getBytes(StandardCharsets.UTF_8).length > PASSWORD_MAX_BYTES) {
			throw new IllegalStateException("ADMIN_LOGIN_ID 는 50자, ADMIN_PASSWORD 는 72바이트 이하여야 합니다.");
		}
		if (adminRepository.findByLoginId(id).isPresent()) {
			return false;
		}
		adminRepository.save(Admin.create(id, passwordEncoder.encode(rawPassword)));
		log.info("운영자 계정을 만들었습니다: {}", id);
		return true;
	}
}
