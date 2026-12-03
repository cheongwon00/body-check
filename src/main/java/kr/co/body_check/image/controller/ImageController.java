package kr.co.body_check.image.controller;

import kr.co.body_check.global.dto.PageResponse;
import kr.co.body_check.global.web.RaterKey;
import kr.co.body_check.image.dto.ImageDeleteRequest;
import kr.co.body_check.image.dto.ImageResponse;
import kr.co.body_check.image.dto.ImageUploadResponse;
import kr.co.body_check.image.service.ImageService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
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

	/**
	 * 최신순 사진 목록. 예: GET /api/images?page=0  (한 페이지 6장, page 는 0부터)
	 */
	@GetMapping
	public PageResponse<ImageResponse> getRecent(
			@RequestParam(value = "page", defaultValue = "0") int page) {
		return imageService.getRecent(page);
	}

	/**
	 * 닉네임으로 사진 조회. 예: GET /api/images/nickname/쇠질중독
	 *
	 * 주소에 "nickname" 을 한 단계 둔 이유: 나중에 /api/images/random 같은 주소를 추가해도
	 * 닉네임 자리와 겹치지 않게 하기 위해서다.
	 */
	@GetMapping("/nickname/{nickname}")
	public ImageResponse getByNickname(@PathVariable("nickname") String nickname) {
		return imageService.getByNickname(nickname);
	}

	/**
	 * 랜덤 평가용 사진 한 장. 이 평가자가 아직 평가하지 않은 사진 중에서 무작위로 고른다.
	 *
	 * 예: GET /api/images/random?exclude=12,35  (헤더 X-Rater-Key: 브라우저가 만든 UUID)
	 * exclude 는 화면이 방금 넘긴 사진 번호들이다. 더 보여 줄 사진이 없으면 204 를 돌려준다.
	 */
	@GetMapping("/random")
	public ResponseEntity<ImageResponse> getRandom(
			@RequestHeader(value = RaterKey.HEADER, required = false) String raterKey,
			@RequestParam(value = "exclude", required = false) String exclude) {
		return imageService.getRandom(raterKey, exclude)
				.map(ResponseEntity::ok)
				.orElseGet(() -> ResponseEntity.noContent().build());
	}

	/**
	 * 본인 사진 삭제. JSON 본문으로 nickname, password 를 받는다.
	 *
	 * DELETE 가 아니라 POST 인 이유: 본문이 있는 DELETE 요청은 중간 장비가 본문을 버리는 경우가 있다.
	 */
	@PostMapping(value = "/delete", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<Void> delete(@RequestBody ImageDeleteRequest request) {
		imageService.delete(request.nickname(), request.password());
		return ResponseEntity.noContent().build();
	}
}
