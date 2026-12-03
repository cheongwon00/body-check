package kr.co.body_check.global.exception;

import org.springframework.http.HttpStatus;

/**
 * 서비스에서 내려 주는 오류의 종류. 화면은 code 값으로 분기한다.
 */
public enum ErrorCode {

	INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),
	INVALID_NICKNAME(HttpStatus.BAD_REQUEST, "닉네임은 한글, 영문, 숫자, 밑줄(_)로 2~20자여야 합니다."),
	INVALID_PASSWORD(HttpStatus.BAD_REQUEST, "비밀번호는 4~50자여야 합니다."),
	IMAGE_REQUIRED(HttpStatus.BAD_REQUEST, "사진을 선택해 주세요."),
	UNSUPPORTED_IMAGE_TYPE(HttpStatus.BAD_REQUEST, "JPEG, PNG, WebP 사진만 올릴 수 있습니다."),
	INVALID_IMAGE(HttpStatus.BAD_REQUEST, "사진 파일을 읽을 수 없습니다."),
	IMAGE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "사진 용량이 너무 큽니다."),
	INVALID_RATER_KEY(HttpStatus.BAD_REQUEST, "평가자 식별값(X-Rater-Key)이 올바르지 않습니다."),
	INVALID_INQUIRY(HttpStatus.BAD_REQUEST, "문의 내용은 1~1000자로 입력해 주세요."),
	INVALID_SCORE(HttpStatus.BAD_REQUEST, "점수는 1점에서 5점 사이여야 합니다."),
	UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
	ADMIN_LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "아이디 또는 비밀번호가 올바르지 않습니다."),
	PASSWORD_MISMATCH(HttpStatus.FORBIDDEN, "비밀번호가 일치하지 않습니다."),
	IMAGE_NOT_FOUND(HttpStatus.NOT_FOUND, "사진을 찾을 수 없습니다."),
	INQUIRY_NOT_FOUND(HttpStatus.NOT_FOUND, "문의를 찾을 수 없습니다."),
	NICKNAME_DUPLICATED(HttpStatus.CONFLICT, "이미 사용 중인 닉네임입니다."),
	ALREADY_RATED(HttpStatus.CONFLICT, "이미 평가한 사진입니다."),
	IMAGE_ALREADY_DELETED(HttpStatus.CONFLICT, "이미 삭제된 사진입니다."),
	ADMIN_LOGIN_LOCKED(HttpStatus.TOO_MANY_REQUESTS, "로그인 시도가 너무 많습니다. 잠시 뒤 다시 시도해 주세요."),
	INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "일시적인 오류가 발생했습니다.");

	private final HttpStatus status;
	private final String message;

	ErrorCode(HttpStatus status, String message) {
		this.status = status;
		this.message = message;
	}

	public HttpStatus getStatus() {
		return status;
	}

	public String getMessage() {
		return message;
	}
}
