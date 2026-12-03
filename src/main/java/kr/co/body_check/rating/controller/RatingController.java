package kr.co.body_check.rating.controller;

import kr.co.body_check.global.web.RaterKey;
import kr.co.body_check.rating.dto.RatingRequest;
import kr.co.body_check.rating.dto.RatingResponse;
import kr.co.body_check.rating.service.RatingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RatingController {

	private final RatingService ratingService;

	public RatingController(RatingService ratingService) {
		this.ratingService = ratingService;
	}

	/**
	 * 사진 평가. 예: POST /api/images/12/ratings  본문 {"score": 4}  헤더 X-Rater-Key: 브라우저가 만든 UUID
	 */
	@PostMapping(value = "/api/images/{imageId}/ratings", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<RatingResponse> rate(
			@PathVariable("imageId") Long imageId,
			@RequestHeader(value = RaterKey.HEADER, required = false) String raterKey,
			@RequestBody RatingRequest request) {
		RatingResponse response = ratingService.rate(imageId, raterKey, request.score());
		return ResponseEntity.status(HttpStatus.CREATED).body(response);
	}
}
