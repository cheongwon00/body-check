package kr.co.body_check.rating.repository;

import kr.co.body_check.rating.domain.Rating;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RatingRepository extends JpaRepository<Rating, Long> {

	boolean existsByImageIdAndRaterKey(Long imageId, String raterKey);
}
