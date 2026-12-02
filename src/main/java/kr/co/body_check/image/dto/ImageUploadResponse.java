package kr.co.body_check.image.dto;

import kr.co.body_check.image.domain.Image;

/**
 * 업로드 결과. 비밀번호는 (암호화된 값이라도) 절대 담지 않는다.
 */
public record ImageUploadResponse(Long id, String nickname, String imageUrl) {

	public static ImageUploadResponse from(Image image) {
		return new ImageUploadResponse(image.getId(), image.getNickname(), image.getImageUrl());
	}
}
