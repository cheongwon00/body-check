package kr.co.body_check.global.web;

import java.util.Optional;
import java.util.regex.Pattern;
import kr.co.body_check.global.exception.BusinessException;
import kr.co.body_check.global.exception.ErrorCode;

/**
 * 평가자 식별값(rater_key). 로그인이 없어서 회원 번호 대신 쓴다.
 * 브라우저가 처음 접속할 때 UUID 를 만들어 저장해 두고, 모든 요청에 X-Rater-Key 헤더로 보낸다.
 * 평가자 구분과 일별 방문자 집계에 함께 쓴다.
 */
public final class RaterKey {

	/** 요청 헤더 이름 */
	public static final String HEADER = "X-Rater-Key";

	private static final Pattern UUID_FORMAT = Pattern.compile(
			"^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

	private RaterKey() {
	}

	/**
	 * 형식이 맞으면 소문자로 맞춰 돌려주고, 아니면 비어 있다. 값이 없어도 요청을 막지 않을 때 쓴다 (방문 기록).
	 */
	public static Optional<String> parse(String value) {
		if (value == null || !UUID_FORMAT.matcher(value.trim()).matches()) {
			return Optional.empty();
		}
		return Optional.of(value.trim().toLowerCase());
	}

	/**
	 * 형식을 확인하고 소문자로 맞춰 돌려준다. 아무 문자열이나 DB 에 쌓이지 않게 UUID 형식만 받는다.
	 */
	public static String validated(String value) {
		if (value == null || !UUID_FORMAT.matcher(value.trim()).matches()) {
			throw new BusinessException(ErrorCode.INVALID_RATER_KEY);
		}
		return value.trim().toLowerCase();
	}
}
