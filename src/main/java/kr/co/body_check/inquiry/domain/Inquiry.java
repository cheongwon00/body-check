package kr.co.body_check.inquiry.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import kr.co.body_check.admin.domain.Admin;
import kr.co.body_check.global.entity.BaseCreatedEntity;

/**
 * 사용자가 남긴 문의.
 */
@Entity
@Table(
		name = "inquiry",
		indexes = {
				@Index(name = "idx_inquiry_status", columnList = "status, created_at")
		}
)
public class Inquiry extends BaseCreatedEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "content", nullable = false, columnDefinition = "TEXT")
	private String content;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private InquiryStatus status = InquiryStatus.PENDING;

	@Column(name = "processed_at")
	private LocalDateTime processedAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "processed_by")
	private Admin processedBy;

	protected Inquiry() {
		// JPA 용 기본 생성자
	}

	private Inquiry(String content) {
		this.content = content;
	}

	public static Inquiry create(String content) {
		return new Inquiry(content);
	}

	/** 운영자가 처리 완료로 바꾼다. */
	public void markDone(Admin admin, LocalDateTime now) {
		this.status = InquiryStatus.DONE;
		this.processedBy = admin;
		this.processedAt = now;
	}

	/** 미처리 상태로 되돌린다. */
	public void reopen() {
		this.status = InquiryStatus.PENDING;
		this.processedBy = null;
		this.processedAt = null;
	}

	public Long getId() {
		return id;
	}

	public String getContent() {
		return content;
	}

	public InquiryStatus getStatus() {
		return status;
	}

	public LocalDateTime getProcessedAt() {
		return processedAt;
	}

	public Admin getProcessedBy() {
		return processedBy;
	}
}
