package kr.co.body_check.admin.security;

import kr.co.body_check.admin.domain.Admin;
import kr.co.body_check.admin.repository.AdminRepository;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Spring Security 가 운영자 계정을 찾을 때 쓰는 서비스.
 * admin 테이블의 login_id 로 조회하고 ROLE_ADMIN 권한을 준다.
 */
@Service
public class AdminUserDetailsService implements UserDetailsService {

	private final AdminRepository adminRepository;

	public AdminUserDetailsService(AdminRepository adminRepository) {
		this.adminRepository = adminRepository;
	}

	@Override
	@Transactional(readOnly = true)
	public UserDetails loadUserByUsername(String loginId) throws UsernameNotFoundException {
		Admin admin = adminRepository.findByLoginId(loginId)
				.orElseThrow(() -> new UsernameNotFoundException("admin not found"));

		return User.withUsername(admin.getLoginId())
				.password(admin.getPassword())
				.roles("ADMIN")
				.build();
	}
}
