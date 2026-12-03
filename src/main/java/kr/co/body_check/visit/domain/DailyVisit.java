package kr.co.body_check.visit.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import kr.co.body_check.global.entity.BaseCreatedEntity;

/**
 * 하루 방문 기록. 한 브라우저(visitor_key)가 그날 처음 들어왔을 때 한 줄만 남긴다.
 * 날짜별로 줄 수를 세면 일별 방문자 수가 된다.
 */
@Entity
@Table(
		name = "daily_visit",
		uniqueConstraints = {
				@UniqueConstraint(name = "uk_daily_visit", columnNames = {"visit_date", "visitor_key"})
		}
)
public class DailyVisit extends BaseCreatedEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 방문한 날 (한국 시간 기준) */
	@Column(name = "visit_date", nullable = false)
	private LocalDate visitDate;

	/** 브라우저 식별값 (X-Rater-Key 와 같은 값) */
	@Column(name = "visitor_key", nullable = false, length = 36)
	private String visitorKey;

	protected DailyVisit() {
		// JPA 용 기본 생성자
	}

	private DailyVisit(LocalDate visitDate, String visitorKey) {
		this.visitDate = visitDate;
		this.visitorKey = visitorKey;
	}

	public static DailyVisit of(LocalDate visitDate, String visitorKey) {
		return new DailyVisit(visitDate, visitorKey);
	}

	public Long getId() {
		return id;
	}

	public LocalDate getVisitDate() {
		return visitDate;
	}

	public String getVisitorKey() {
		return visitorKey;
	}
}
