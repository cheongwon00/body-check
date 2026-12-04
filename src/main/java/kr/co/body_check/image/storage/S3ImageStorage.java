package kr.co.body_check.image.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/**
 * AWS S3 버킷에 사진을 저장한다. 운영 서버용 구현.
 *
 * 사진은 버킷 안의 "{keyPrefix}/{파일 이름}" 위치(키)에 올라가고,
 * 화면은 "{baseUrl}/{keyPrefix}/{파일 이름}" 주소로 S3 에서 직접 받아 간다 (Spring 서버를 거치지 않는다).
 *
 * 이 클래스는 설정값을 직접 읽지 않는다. 어떤 버킷을 쓸지는 S3StorageConfig 가 정해서 넘겨준다.
 */
public class S3ImageStorage implements ImageStorage {

	private static final Logger log = LoggerFactory.getLogger(S3ImageStorage.class);

	/** ImageProcessor 가 모든 사진을 JPEG 로 다시 만들기 때문에 항상 JPEG 다. */
	private static final String CONTENT_TYPE = "image/jpeg";
	/**
	 * 브라우저가 사진을 1년 동안 기억해 두고 다시 받지 않게 한다.
	 * 파일 이름이 매번 새로 만드는 UUID 라서 같은 주소의 내용이 바뀔 일이 없다.
	 */
	private static final String CACHE_CONTROL = "public, max-age=31536000, immutable";

	private final S3Client s3;
	private final String bucket;
	private final String keyPrefix;
	private final String baseUrl;

	/**
	 * @param keyPrefix 버킷 안에서 사진을 모아 둘 폴더 이름 (예: images)
	 * @param baseUrl   사진을 불러올 주소의 앞부분 (예: https://버킷.s3.ap-northeast-2.amazonaws.com)
	 */
	public S3ImageStorage(S3Client s3, String bucket, String keyPrefix, String baseUrl) {
		this.s3 = s3;
		this.bucket = bucket;
		this.keyPrefix = trimSlashes(keyPrefix);
		this.baseUrl = trimSlashes(baseUrl);
		if (this.keyPrefix.isEmpty()) {
			// 폴더 없이 버킷 맨 위에 두면, 삭제할 때 사진이 아닌 다른 파일까지 지울 수 있는 주소가 된다.
			throw new IllegalArgumentException("keyPrefix must not be empty");
		}
	}

	@Override
	public String upload(byte[] content, String fileName) {
		String key = keyOf(fileName);
		s3.putObject(
				PutObjectRequest.builder()
						.bucket(bucket)
						.key(key)
						.contentType(CONTENT_TYPE)
						.cacheControl(CACHE_CONTROL)
						.build(),
				RequestBody.fromBytes(content));
		return baseUrl + "/" + key;
	}

	@Override
	public void delete(String imageUrl) {
		String prefix = baseUrl + "/" + keyPrefix + "/";
		if (imageUrl == null || !imageUrl.startsWith(prefix)) {
			// 이 버킷의 사진 주소가 아니다 (예: 로컬 저장소를 쓰던 때 올린 사진). 지울 것이 없다.
			log.warn("skip deleting image outside this bucket: {}", imageUrl);
			return;
		}
		// 없는 파일을 지워도 S3 는 오류를 내지 않는다. 그래서 두 번 지워도 안전하다.
		s3.deleteObject(DeleteObjectRequest.builder()
				.bucket(bucket)
				.key(keyOf(imageUrl.substring(prefix.length())))
				.build());
	}

	/** 파일 이름에 폴더를 붙여 버킷 안의 위치(키)를 만든다. 다른 폴더를 가리키는 이름은 거절한다. */
	private String keyOf(String fileName) {
		if (fileName == null || fileName.isBlank() || fileName.contains("/") || fileName.contains("\\")
				|| fileName.contains("..")) {
			throw new IllegalArgumentException("invalid file name");
		}
		return keyPrefix + "/" + fileName;
	}

	private static String trimSlashes(String value) {
		String result = (value == null) ? "" : value.trim();
		while (result.startsWith("/")) {
			result = result.substring(1);
		}
		while (result.endsWith("/")) {
			result = result.substring(0, result.length() - 1);
		}
		return result;
	}
}
