package kr.co.body_check.visit.repository;

import java.time.LocalDate;
import kr.co.body_check.visit.domain.DailyVisit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DailyVisitRepository extends JpaRepository<DailyVisit, Long> {

	boolean existsByVisitDateAndVisitorKey(LocalDate visitDate, String visitorKey);

	/** 그날의 방문자 수 */
	long countByVisitDate(LocalDate visitDate);
}
