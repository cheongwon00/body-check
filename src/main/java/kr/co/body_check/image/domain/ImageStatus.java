package kr.co.body_check.image.domain;

/**
 * 사진의 운영자 처리 상태.
 */
public enum ImageStatus {
	/** 업로드 직후, 운영자가 아직 확인하지 않음 */
	PENDING,
	/** 운영자가 승인함 */
	APPROVED,
	/** 운영자 또는 본인이 삭제함 */
	DELETED
}
