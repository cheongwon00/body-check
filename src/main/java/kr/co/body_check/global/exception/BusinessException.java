package kr.co.body_check.global.exception;

/**
 * 서비스 규칙을 어겼을 때 던지는 예외. GlobalExceptionHandler 가 응답으로 바꾼다.
 */
public class BusinessException extends RuntimeException {

	private final ErrorCode errorCode;

	public BusinessException(ErrorCode errorCode) {
		super(errorCode.getMessage());
		this.errorCode = errorCode;
	}

	public ErrorCode getErrorCode() {
		return errorCode;
	}
}
