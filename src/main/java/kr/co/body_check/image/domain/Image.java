package kr.co.body_check.image.domain;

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
import java.math.BigDecimal;
import java.time.LocalDateTime;
import kr.co.body_check.admin.domain.Admin;
import kr.co.body_check.global.entity.BaseCreatedEntity;

/**
 * 업로드된 몸 사진. 로그인이 없으므로 닉네임과 비밀번호가 사진에 붙는다.
 *
 * rating_sum, rating_count, avg_score 는 평가가 들어올 때마다 갱신해 두는 집계 값이다.
 * 갱신은 ImageRepository.applyRating 의 UPDATE 한 번으로 처리한다.
 */
@Entity
@Table(
		name = "image",
		indexes = {
				@Index(name = "idx_image_ranking", columnList = "status, avg_score, rating_count"),
				@Index(name = "idx_image_recent", columnList = "status, created_at")
		}
)
public class Image extends BaseCreatedEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "nickname", nullable = false, unique = true, length = 20)
	private String nickname;

	/** BCrypt 로 암호화한 값만 저장한다. */
	@Column(name = "password", nullable = false, length = 100)
	private String password;

	@Column(name = "image_url", nullable = false, length = 500)
	private String imageUrl;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private ImageStatus status = ImageStatus.PENDING;

	@Column(name = "rating_sum", nullable = false)
	private int ratingSum = 0;

	@Column(name = "rating_count", nullable = false)
	private int ratingCount = 0;

	@Column(name = "avg_score", nullable = false, precision = 3, scale = 2)
	private BigDecimal avgScore = BigDecimal.ZERO;

	@Column(name = "reviewed_at")
	private LocalDateTime reviewedAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "reviewed_by")
	private Admin reviewedBy;

	protected Image() {
		// JPA 용 기본 생성자
	}

	private Image(String nickname, String encodedPassword, String imageUrl) {
		this.nickname = nickname;
		this.password = encodedPassword;
		this.imageUrl = imageUrl;
	}

	/**
	 * 새 사진을 만든다. password 는 반드시 암호화된 값을 넘긴다.
	 */
	public static Image create(String nickname, String encodedPassword, String imageUrl) {
		return new Image(nickname, encodedPassword, imageUrl);
	}

	/** 운영자가 승인한다. */
	public void approve(Admin admin, LocalDateTime now) {
		this.status = ImageStatus.APPROVED;
		this.reviewedBy = admin;
		this.reviewedAt = now;
	}

	/** 운영자가 승인을 취소하고 미처리로 되돌린다. 처리 기록도 함께 지운다. */
	public void resetToPending() {
		this.status = ImageStatus.PENDING;
		this.reviewedBy = null;
		this.reviewedAt = null;
	}

	/** 운영자가 삭제 처리한다. */
	public void deleteByAdmin(Admin admin, LocalDateTime now) {
		this.status = ImageStatus.DELETED;
		this.reviewedBy = admin;
		this.reviewedAt = now;
	}

	/**
	 * 올린 사람이 직접 삭제한다. 행은 남기고 상태만 바꾼다.
	 * 운영자가 처리한 것이 아니므로 reviewed_at, reviewed_by 는 건드리지 않는다.
	 */
	public void deleteByOwner() {
		this.status = ImageStatus.DELETED;
	}

	public boolean isDeleted() {
		return this.status == ImageStatus.DELETED;
	}

	public Long getId() {
		return id;
	}

	public String getNickname() {
		return nickname;
	}

	public String getPassword() {
		return password;
	}

	public String getImageUrl() {
		return imageUrl;
	}

	public ImageStatus getStatus() {
		return status;
	}

	public int getRatingSum() {
		return ratingSum;
	}

	public int getRatingCount() {
		return ratingCount;
	}

	public BigDecimal getAvgScore() {
		return avgScore;
	}

	public LocalDateTime getReviewedAt() {
		return reviewedAt;
	}

	public Admin getReviewedBy() {
		return reviewedBy;
	}
}
