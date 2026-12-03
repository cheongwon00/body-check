package kr.co.body_check.image.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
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

	/** 특정 상태의 목록 (정렬은 Pageable 로 넘긴다). 운영자의 "미처리 사진" 목록에 쓴다. */
	Page<Image> findByStatus(ImageStatus status, Pageable pageable);

	/**
	 * 특정 상태가 아닌 목록. 사용자 화면은 승인 전 사진도 보여 주므로 findByStatusNot(DELETED, ...) 로 쓴다.
	 */
	Page<Image> findByStatusNot(ImageStatus status, Pageable pageable);

	/**
	 * 랭킹 대상: 특정 상태(DELETED)가 아니고 최소 평가 수 이상인 사진.
	 * 정렬 기준과 개수(TOP 20)는 Pageable 로 넘긴다. List 로 받으므로 전체 개수를 세는 쿼리는 나가지 않는다.
	 */
	List<Image> findByStatusNotAndRatingCountGreaterThanEqual(
			ImageStatus status, int minRatingCount, Pageable pageable);

	/**
	 * 랭킹에서 주어진 사진보다 앞에 있는 사진의 수. 등수 = 이 값 + 1.
	 *
	 * "앞"의 기준은 랭킹 목록의 정렬과 똑같이 맞춘다 (RankingService.RANKING_ORDER):
	 * 평균 점수 높은 순 → 평가 수 많은 순 → 먼저 올린 순 → id 작은 순.
	 * 기준이 다르면 목록에 보이는 순위와 상세 조회의 순위가 어긋난다.
	 */
	@Query("""
			select count(i) from Image i
			 where i.status <> :excludedStatus
			   and i.ratingCount >= :minRatingCount
			   and (i.avgScore > :avgScore
			     or (i.avgScore = :avgScore and i.ratingCount > :ratingCount)
			     or (i.avgScore = :avgScore and i.ratingCount = :ratingCount and i.createdAt < :createdAt)
			     or (i.avgScore = :avgScore and i.ratingCount = :ratingCount and i.createdAt = :createdAt
			         and i.id < :id))
			""")
	long countRankedAhead(@Param("excludedStatus") ImageStatus excludedStatus,
			@Param("minRatingCount") int minRatingCount,
			@Param("avgScore") BigDecimal avgScore,
			@Param("ratingCount") int ratingCount,
			@Param("createdAt") LocalDateTime createdAt,
			@Param("id") Long id);

	/**
	 * 랜덤 평가용 사진 한 장.
	 * 삭제되지 않았고, 이 평가자가 아직 평가하지 않았고, 제외 목록(방금 넘긴 사진)에 없는 것 중 무작위.
	 *
	 * ORDER BY RAND() 는 조건에 맞는 사진 전체에 난수를 매겨 정렬하므로 사진이 아주 많아지면 느려진다.
	 * 수천 장 규모에서는 충분하고, 응답 속도가 느려지면 그때 방식을 바꾼다.
	 *
	 * @param excludeIds 비어 있으면 안 된다 (IN () 은 SQL 오류). 제외할 것이 없으면 -1 하나를 넣어 넘긴다.
	 */
	@Query(value = """
			SELECT i.* FROM image i
			 WHERE i.status <> 'DELETED'
			   AND i.id NOT IN (:excludeIds)
			   AND NOT EXISTS (SELECT 1 FROM rating r
			                    WHERE r.image_id = i.id AND r.rater_key = :raterKey)
			 ORDER BY RAND()
			 LIMIT 1
			""", nativeQuery = true)
	Optional<Image> findRandomUnrated(@Param("raterKey") String raterKey,
			@Param("excludeIds") Collection<Long> excludeIds);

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
