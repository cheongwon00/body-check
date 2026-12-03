package kr.co.body_check.admin.controller;

import kr.co.body_check.admin.dto.AdminLoginRequest;
import kr.co.body_check.admin.dto.AdminLoginResponse;
import kr.co.body_check.admin.service.AdminAuthService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminAuthController {

	private final AdminAuthService adminAuthService;

	public AdminAuthController(AdminAuthService adminAuthService) {
		this.adminAuthService = adminAuthService;
	}

	/**
	 * 운영자 로그인. 예: POST /api/admin/login  본문 {"loginId": "admin", "password": "..."}
	 * 이 주소만 토큰 없이 부를 수 있다.
	 */
	@PostMapping(value = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
	public AdminLoginResponse login(@RequestBody AdminLoginRequest request) {
		return adminAuthService.login(request.loginId(), request.password());
	}
}
