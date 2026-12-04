package kr.co.body_check.image.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/**
 * 사진 저장소를 S3 로 쓸 때의 설정. app.storage.type 이 s3 일 때만 켜진다
 * (기본값은 local 이라 내 컴퓨터와 테스트에서는 이 설정이 통째로 꺼져 있다).
 */
@Configuration
@ConditionalOnProperty(name = "app.storage.type", havingValue = "s3")
public class S3StorageConfig {

	/**
	 * S3 에 요청을 보내는 클라이언트.
	 *
	 * 접근 키를 여기에 적지 않는다. AWS SDK 가 실행 환경에서 알아서 찾는다:
	 * - EC2 에서는 인스턴스에 붙인 IAM 역할 (키를 어디에도 저장하지 않아도 된다)
	 * - 내 컴퓨터에서는 환경 변수 AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY 또는 ~/.aws/credentials
	 */
	@Bean
	public S3Client s3Client(@Value("${app.storage.s3.region}") String region) {
		return S3Client.builder().region(Region.of(region)).build();
	}

	@Bean
	public ImageStorage s3ImageStorage(
			S3Client s3Client,
			@Value("${app.storage.s3.bucket:}") String bucket,
			@Value("${app.storage.s3.region}") String region,
			@Value("${app.storage.s3.key-prefix:images}") String keyPrefix,
			@Value("${app.storage.s3.base-url:}") String baseUrl) {
		if (bucket.isBlank()) {
			throw new IllegalStateException("IMAGE_STORAGE_TYPE 이 s3 이면 S3_BUCKET 에 버킷 이름을 적어야 합니다.");
		}
		return new S3ImageStorage(s3Client, bucket, keyPrefix,
				baseUrl.isBlank() ? defaultBaseUrl(bucket, region) : baseUrl);
	}

	/** 따로 정하지 않았을 때의 사진 주소: S3 가 버킷마다 주는 기본 주소. */
	static String defaultBaseUrl(String bucket, String region) {
		return "https://" + bucket + ".s3." + region + ".amazonaws.com";
	}
}
