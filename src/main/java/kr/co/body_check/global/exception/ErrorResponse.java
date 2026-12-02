package kr.co.body_check.global.exception;

/**
 * 오류 응답 본문. 예: {"code": "ALREADY_RATED", "message": "이미 평가한 사진입니다."}
 */
public record ErrorResponse(String code, String message) {

	public static ErrorResponse of(ErrorCode errorCode) {
		return new ErrorResponse(errorCode.name(), errorCode.getMessage());
	}
}
