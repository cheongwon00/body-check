package kr.co.body_check.global.config;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * 보안 설정.
 *
 * - 일반 사용자: 로그인 없이 모든 공개 API 사용
 * - 운영자: /api/admin/** 는 ROLE_ADMIN 인증 필요
 *
 * 규칙은 위에서부터 차례로 적용되므로 구체적인 경로를 먼저 쓰고 anyRequest 를 마지막에 둔다.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

	private final List<String> allowedOrigins;

	public SecurityConfig(@Value("${app.cors.allowed-origins}") List<String> allowedOrigins) {
		this.allowedOrigins = allowedOrigins;
	}

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		http
				.authorizeHttpRequests(auth -> auth
						.requestMatchers("/api/admin/login").permitAll()
						.requestMatchers("/api/admin/**").hasRole("ADMIN")
						.anyRequest().permitAll()
				)
				// 화면은 React 가 담당하므로 Spring 기본 로그인 페이지와 Basic 인증은 끈다.
				.formLogin(form -> form.disable())
				.httpBasic(basic -> basic.disable())
				// 인증 없이 운영자 API 를 부르면 /login 이동 대신 401 을 돌려준다.
				.exceptionHandling(ex -> ex
						.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
				)
				.cors(cors -> cors.configurationSource(corsConfigurationSource()))
				// TODO: 운영자 로그인을 세션 쿠키로 구현할 때 CSRF 보호를 다시 검토한다.
				//       지금은 공개 API(평가, 업로드)가 토큰 없이 호출되어야 해서 꺼 둔다.
				.csrf(csrf -> csrf.disable());

		return http.build();
	}

	/** 운영자 비밀번호와 사진 삭제용 비밀번호를 암호화할 때 함께 쓴다. */
	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	public CorsConfigurationSource corsConfigurationSource() {
		CorsConfiguration config = new CorsConfiguration();
		config.setAllowedOrigins(allowedOrigins);
		config.setAllowedMethods(List.of("GET", "POST", "PATCH", "DELETE", "OPTIONS"));
		config.setAllowedHeaders(List.of("*"));
		config.setAllowCredentials(true);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/api/**", config);
		return source;
	}
}
