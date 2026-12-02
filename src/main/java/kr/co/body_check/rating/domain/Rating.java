package kr.co.body_check.rating.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import kr.co.body_check.global.entity.BaseCreatedEntity;
import kr.co.body_check.image.domain.Image;

/**
 * 평가 한 건의 원본 기록.
 *
 * (image_id, rater_key) 유니크 제약으로 한 평가자가 한 사진에 한 번만 평가하게 한다.
 * rater_key 는 브라우저가 만들어 보내는 임의의 식별값이다 (회원 번호를 대신한다).
 */
@Entity
@Table(
		name = "rating",
		uniqueConstraints = {
				@UniqueConstraint(name = "uk_rating_image_rater", columnNames = {"image_id", "rater_key"})
		},
		indexes = {
				@Index(name = "idx_rating_rater", columnList = "rater_key")
		}
)
public class Rating extends BaseCreatedEntity {

	public static final int MIN_SCORE = 1;
	public static final int MAX_SCORE = 5;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "image_id", nullable = false)
	private Image image;

	@Column(name = "rater_key", nullable = false, length = 36)
	private String raterKey;

	@Column(name = "score", nullable = false)
	private int score;

	protected Rating() {
		// JPA 용 기본 생성자
	}

	private Rating(Image image, String raterKey, int score) {
		this.image = image;
		this.raterKey = raterKey;
		this.score = score;
	}

	public static Rating create(Image image, String raterKey, int score) {
		if (score < MIN_SCORE || score > MAX_SCORE) {
			throw new IllegalArgumentException("score must be between 1 and 5");
		}
		return new Rating(image, raterKey, score);
	}

	public Long getId() {
		return id;
	}

	public Image getImage() {
		return image;
	}

	public String getRaterKey() {
		return raterKey;
	}

	public int getScore() {
		return score;
	}
}
