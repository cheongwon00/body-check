package kr.co.body_check.visit.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 방문 기록을 적용할 주소를 정한다.
 * 사용자 화면이 부르는 공개 API 만 센다. 운영자 API, 상태 확인, 사진 파일 요청은 세지 않는다.
 */
@Configuration
public class VisitWebConfig implements WebMvcConfigurer {

	private final VisitInterceptor visitInterceptor;

	public VisitWebConfig(VisitInterceptor visitInterceptor) {
		this.visitInterceptor = visitInterceptor;
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(visitInterceptor)
				.addPathPatterns("/api/**")
				.excludePathPatterns("/api/admin/**", "/api/health");
	}
}
