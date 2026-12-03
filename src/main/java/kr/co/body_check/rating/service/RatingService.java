package kr.co.body_check.rating.service;

import kr.co.body_check.global.exception.BusinessException;
import kr.co.body_check.global.exception.ErrorCode;
import kr.co.body_check.global.web.RaterKey;
import kr.co.body_check.image.domain.Image;
import kr.co.body_check.image.repository.ImageRepository;
import kr.co.body_check.rating.domain.Rating;
import kr.co.body_check.rating.dto.RatingResponse;
import kr.co.body_check.rating.repository.RatingRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RatingService {

	private final RatingRepository ratingRepository;
	private final ImageRepository imageRepository;

	public RatingService(RatingRepository ratingRepository, ImageRepository imageRepository) {
		this.ratingRepository = ratingRepository;
		this.imageRepository = imageRepository;
	}

	/**
	 * 사진에 점수를 준다. 한 평가자는 한 사진에 한 번만 평가할 수 있고, 고치거나 취소할 수 없다.
	 *
	 * 평가 기록 저장(원본)과 사진의 합계·개수·평균 갱신(집계)을 한 트랜잭션으로 묶는다.
	 * 둘 중 하나만 반영되면 점수가 어긋나기 때문이다. 중간에 실패하면 둘 다 되돌려진다.
	 */
	@Transactional
	public RatingResponse rate(Long imageId, String rawRaterKey, Integer score) {
		String raterKey = RaterKey.validated(rawRaterKey);
		if (score == null || score < Rating.MIN_SCORE || score > Rating.MAX_SCORE) {
			throw new BusinessException(ErrorCode.INVALID_SCORE);
		}

		Image image = imageRepository.findById(imageId)
				.filter(found -> !found.isDeleted())
				.orElseThrow(() -> new BusinessException(ErrorCode.IMAGE_NOT_FOUND));

		if (ratingRepository.existsByImageIdAndRaterKey(imageId, raterKey)) {
			throw new BusinessException(ErrorCode.ALREADY_RATED);
		}

		try {
			ratingRepository.saveAndFlush(Rating.create(image, raterKey, score));
		}
		catch (DataIntegrityViolationException e) {
			// 위의 확인과 저장 사이에 같은 평가자의 요청이 먼저 들어온 경우 (버튼 연타 등).
			// (image_id, rater_key) 유니크 제약이 마지막으로 막아 준다.
			throw new BusinessException(ErrorCode.ALREADY_RATED);
		}

		// 읽어서 더한 뒤 저장하지 않고, DB 가 직접 더하게 한다 (동시에 들어온 평가가 사라지지 않도록).
		imageRepository.applyRating(imageId, score);

		// applyRating 은 DB 를 직접 고치므로, 갱신된 값을 보려면 다시 읽어야 한다.
		Image updated = imageRepository.findById(imageId)
				.orElseThrow(() -> new BusinessException(ErrorCode.IMAGE_NOT_FOUND));
		return new RatingResponse(imageId, score, updated.getAvgScore(), updated.getRatingCount());
	}
}
