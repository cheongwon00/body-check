package kr.co.body_check.image.controller;

import kr.co.body_check.image.dto.ImageUploadResponse;
import kr.co.body_check.image.service.ImageService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/images")
public class ImageController {

	private final ImageService imageService;

	public ImageController(ImageService imageService) {
		this.imageService = imageService;
	}

	/**
	 * 사진 업로드. multipart/form-data 로 image(파일), nickname, password 를 받는다.
	 *
	 * 값이 빠졌을 때 우리 오류 형식으로 답하려고 required=false 로 받고 서비스에서 검사한다.
	 */
	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<ImageUploadResponse> upload(
			@RequestParam(value = "image", required = false) MultipartFile image,
			@RequestParam(value = "nickname", required = false) String nickname,
			@RequestParam(value = "password", required = false) String password) {
		ImageUploadResponse response = imageService.upload(image, nickname, password);
		return ResponseEntity.status(HttpStatus.CREATED).body(response);
	}
}
