package kr.co.body_check.visit.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.co.body_check.global.web.RaterKey;
import kr.co.body_check.visit.service.VisitRecorder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 공개 API 요청이 들어올 때마다 방문을 기록한다. 어떤 주소에 적용할지는 VisitWebConfig 가 정한다.
 */
@Component
public class VisitInterceptor implements HandlerInterceptor {

	private final VisitRecorder visitRecorder;

	public VisitInterceptor(VisitRecorder visitRecorder) {
		this.visitRecorder = visitRecorder;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		visitRecorder.record(request.getHeader(RaterKey.HEADER));
		return true;
	}
}
