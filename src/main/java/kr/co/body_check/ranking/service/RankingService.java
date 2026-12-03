package kr.co.body_check.ranking.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import kr.co.body_check.global.exception.BusinessException;
import kr.co.body_check.global.exception.ErrorCode;
import kr.co.body_check.image.domain.Image;
import kr.co.body_check.image.domain.ImageStatus;
import kr.co.body_check.image.repository.ImageRepository;
import kr.co.body_check.image.service.ImageService;
import kr.co.body_check.ranking.dto.RankingCardResponse;
import kr.co.body_check.ranking.dto.RankingResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 랭킹은 따로 저장하지 않고, 요청이 올 때마다 image 테이블에서 바로 계산한다.
 * (image 의 avg_score, rating_count 는 평가가 들어올 때마다 갱신되어 있다.)
 *
 * 나중에 바꿀 수 있는 것:
 * - 응답이 느려지면 결과를 잠깐 저장해 두는 캐시를 추가한다.
 * - 화면이 주기적으로 다시 불러오는 대신, 서버가 바뀐 순위를 밀어 주는 방식(SSE, 웹소켓)으로 바꾼다.
 */
@Service
public class RankingService {

	private static final int TOP_SIZE = 20;

	/**
	 * 평균 점수 높은 순 → 평가 수 많은 순 → 먼저 올린 순.
	 * 마지막 기준(id)까지 두는 이유: 기준이 모자라면 새로고침할 때마다 동점인 사진의 순서가 바뀔 수 있다.
	 */
	private static final Sort RANKING_ORDER = Sort.by(
			Sort.Order.desc("avgScore"),
			Sort.Order.desc("ratingCount"),
			Sort.Order.asc("createdAt"),
			Sort.Order.asc("id"));

	/** 카드의 "기준 날짜"는 서버가 어디에 있든 한국 날짜로 찍는다. */
	private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

	private final ImageRepository imageRepository;
	private final ImageService imageService;
	private final int minRatingCount;

	public RankingService(ImageRepository imageRepository, ImageService imageService,
			@Value("${app.ranking.min-rating-count}") int minRatingCount) {
		this.imageRepository = imageRepository;
		this.imageService = imageService;
		this.minRatingCount = minRatingCount;
	}

	/**
	 * 랭킹 TOP 20. 삭제되지 않았고 최소 평가 수를 채운 사진만 대상이다 (승인 전 포함).
	 * 순위는 동점이어도 1, 2, 3 으로 이어서 매긴다.
	 */
	@Transactional(readOnly = true)
	public List<RankingResponse> getTop() {
		Pageable top = PageRequest.of(0, TOP_SIZE, RANKING_ORDER);
		List<Image> images = imageRepository.findByStatusNotAndRatingCountGreaterThanEqual(
				ImageStatus.DELETED, minRatingCount, top);

		List<RankingResponse> ranking = new ArrayList<>(images.size());
		for (int i = 0; i < images.size(); i++) {
			ranking.add(RankingResponse.of(i + 1, images.get(i)));
		}
		return ranking;
	}

	/**
	 * 닉네임으로 한 사람의 순위를 조회한다 (프로필 화면, 랭킹 카드용).
	 *
	 * 순위는 TOP 20 밖이어도 계산해 준다 (예: 57위).
	 * 최소 평가 수를 채우지 못한 사진은 랭킹 대상이 아니므로 rank 가 null 이다.
	 */
	@Transactional(readOnly = true)
	public RankingResponse getByNickname(String rawNickname) {
		if (rawNickname == null || rawNickname.isBlank()) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		Image image = imageRepository.findByNickname(rawNickname.trim())
				.filter(found -> !found.isDeleted())
				.orElseThrow(() -> new BusinessException(ErrorCode.IMAGE_NOT_FOUND));

		return RankingResponse.of(rankOf(image), image);
	}

	/**
	 * 랭킹 카드를 그리는 데 필요한 값을 돌려준다. 비밀번호가 맞는 본인만 받을 수 있다.
	 * 카드 이미지는 서버에서 만들거나 저장하지 않고, 화면이 이 값으로 직접 그린다.
	 *
	 * 최소 평가 수를 채우지 못한 사진도 카드를 만들 수 있다 (rank 가 null → 화면은 "집계 중").
	 */
	@Transactional(readOnly = true)
	public RankingCardResponse getCard(String rawNickname, String password) {
		Image image = imageService.findOwned(rawNickname, password);
		return RankingCardResponse.of(rankOf(image), image, LocalDate.now(KOREA));
	}

	/**
	 * @return 순위. 최소 평가 수를 채우지 못해 랭킹 대상이 아니면 null
	 */
	private Integer rankOf(Image image) {
		if (image.getRatingCount() < minRatingCount) {
			return null;
		}
		long ahead = imageRepository.countRankedAhead(
				ImageStatus.DELETED, minRatingCount,
				image.getAvgScore(), image.getRatingCount(), image.getCreatedAt(), image.getId());
		return (int) ahead + 1;
	}
}
