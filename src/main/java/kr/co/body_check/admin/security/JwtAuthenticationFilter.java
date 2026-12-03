package kr.co.body_check.admin.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 요청의 Authorization: Bearer 토큰을 확인해, 올바르면 이 요청을 운영자(ROLE_ADMIN)의 것으로 표시한다.
 *
 * 토큰이 없거나 틀려도 여기서 막지 않고 그냥 넘긴다. 막는 일은 SecurityConfig 의 경로 규칙이 한다
 * (운영자 경로면 401, 공개 경로면 그대로 통과).
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

	private static final String BEARER_PREFIX = "Bearer ";

	private final JwtProvider jwtProvider;

	public JwtAuthenticationFilter(JwtProvider jwtProvider) {
		this.jwtProvider = jwtProvider;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (header != null && header.startsWith(BEARER_PREFIX)) {
			String token = header.substring(BEARER_PREFIX.length()).trim();
			jwtProvider.parseLoginId(token).ifPresent(loginId ->
					SecurityContextHolder.getContext().setAuthentication(
							new UsernamePasswordAuthenticationToken(
									loginId, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))));
		}
		filterChain.doFilter(request, response);
	}
}
