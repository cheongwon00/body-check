package kr.co.body_check.image.repository;

import java.util.List;
import java.util.Optional;
import kr.co.body_check.image.domain.Image;
import kr.co.body_check.image.domain.ImageStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ImageRepository extends JpaRepository<Image, Long> {

	boolean existsByNickname(String nickname);

	Optional<Image> findByNickname(String nickname);

	/** 상태별 목록 (최신순 정렬은 Pageable 로 넘긴다). 홈 목록과 운영자 목록에 쓴다. */
	Page<Image> findByStatus(ImageStatus status, Pageable pageable);

	/** 랭킹 TOP 20: 최소 평가 수 이상인 사진을 평균 점수, 평가 수 순으로. */
	List<Image> findTop20ByStatusAndRatingCountGreaterThanEqualOrderByAvgScoreDescRatingCountDesc(
			ImageStatus status, int minRatingCount);

	/**
	 * 평가 한 건을 집계 값에 반영한다.
	 *
	 * 읽어서 더한 뒤 저장하면 동시에 들어온 평가가 사라질 수 있으므로,
	 * 데이터베이스가 직접 더하도록 UPDATE 한 번으로 처리한다.
	 * avg_score 를 맨 앞에 둔 이유: MySQL 은 SET 을 왼쪽부터 차례로 적용하므로,
	 * 합계와 개수가 바뀌기 전의 값으로 평균을 계산하기 위해서다.
	 *
	 * @return 갱신된 행 수 (사진이 없으면 0)
	 */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = """
			UPDATE image
			   SET avg_score = ROUND((rating_sum + :score) * 1.0 / (rating_count + 1), 2),
			       rating_sum = rating_sum + :score,
			       rating_count = rating_count + 1
			 WHERE id = :imageId
			""", nativeQuery = true)
	int applyRating(@Param("imageId") Long imageId, @Param("score") int score);
}
