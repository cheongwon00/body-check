package kr.co.body_check.global.config;

import java.util.List;
import kr.co.body_check.admin.security.JwtAuthenticationFilter;
import kr.co.body_check.admin.security.JwtProvider;
import kr.co.body_check.global.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * 보안 설정.
 *
 * - 일반 사용자: 로그인 없이 모든 공개 API 사용
 * - 운영자: /api/admin/** 는 ROLE_ADMIN 인증 필요. 로그인(/api/admin/login)으로 받은 JWT 를
 *   Authorization: Bearer 헤더에 실어 보낸다.
 *
 * 규칙은 위에서부터 차례로 적용되므로 구체적인 경로를 먼저 쓰고 anyRequest 를 마지막에 둔다.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

	private final List<String> allowedOrigins;
	private final JwtProvider jwtProvider;

	public SecurityConfig(@Value("${app.cors.allowed-origins}") List<String> allowedOrigins,
			JwtProvider jwtProvider) {
		this.allowedOrigins = allowedOrigins;
		this.jwtProvider = jwtProvider;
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
				// 로그인 상태는 토큰에 들어 있으므로 서버는 세션을 만들지 않는다.
				.sessionManagement(session -> session
						.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				// 요청의 토큰을 확인해 운영자로 인정하는 필터.
				// 빈으로 등록하지 않고 여기서 직접 만든다 (빈이면 Spring Boot 가 한 번 더 등록해 두 번 실행된다).
				.addFilterBefore(new JwtAuthenticationFilter(jwtProvider),
						UsernamePasswordAuthenticationFilter.class)
				// 인증 없이 운영자 API 를 부르면 /login 이동 대신 401 을 돌려준다.
				.exceptionHandling(ex -> ex
						.authenticationEntryPoint(unauthorizedEntryPoint())
				)
				.cors(cors -> cors.configurationSource(corsConfigurationSource()))
				// CSRF 는 브라우저가 쿠키를 자동으로 보내는 점을 노린 공격이다.
				// 쿠키를 쓰지 않고 토큰을 헤더에 직접 실어 보내므로 꺼 둔다.
				.csrf(csrf -> csrf.disable());

		return http.build();
	}

	/** 토큰이 없거나 잘못됐을 때의 응답. 다른 오류와 같은 모양({"code","message"})으로 내려 준다. */
	private AuthenticationEntryPoint unauthorizedEntryPoint() {
		ErrorCode errorCode = ErrorCode.UNAUTHORIZED;
		String body = "{\"code\":\"" + errorCode.name() + "\",\"message\":\"" + errorCode.getMessage() + "\"}";
		return (request, response, authException) -> {
			response.setStatus(errorCode.getStatus().value());
			response.setContentType(MediaType.APPLICATION_JSON_VALUE);
			response.setCharacterEncoding("UTF-8");
			response.getWriter().write(body);
		};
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
		// 사진 파일도 허용한다. 화면이 랭킹 카드를 그릴 때 사진을 캔버스에 올린 뒤 이미지로 저장하려면 필요하다.
		source.registerCorsConfiguration("/files/**", config);
		return source;
	}
}
