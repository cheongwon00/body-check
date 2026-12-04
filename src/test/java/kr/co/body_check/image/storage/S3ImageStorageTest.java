package kr.co.body_check.image.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;

/**
 * S3 저장소 테스트. 실제 AWS 에 접속하지 않고, 요청을 받아 적기만 하는 가짜 클라이언트로 확인한다.
 *
 * 이 테스트로 확인하지 못하는 것:
 * - 실제 버킷에 올라가는지, 권한(IAM)과 버킷 설정(공개 읽기, CORS)이 맞는지: 배포한 뒤 직접 확인한다.
 */
class S3ImageStorageTest {

	private static final String BASE_URL = "https://my-bucket.s3.ap-northeast-2.amazonaws.com";

	private final FakeS3Client s3 = new FakeS3Client();
	private final S3ImageStorage storage = new S3ImageStorage(s3, "my-bucket", "images", BASE_URL + "/");

	@Test
	void 올리면_폴더_아래에_JPEG로_저장하고_주소를_돌려준다() {
		String url = storage.upload(new byte[] {1, 2, 3}, "abc.jpg");

		assertThat(url).isEqualTo(BASE_URL + "/images/abc.jpg");
		assertThat(s3.puts).hasSize(1);
		PutObjectRequest request = s3.puts.get(0);
		assertThat(request.bucket()).isEqualTo("my-bucket");
		assertThat(request.key()).isEqualTo("images/abc.jpg");
		assertThat(request.contentType()).isEqualTo("image/jpeg");
		assertThat(request.cacheControl()).contains("max-age=31536000");
		assertThat(s3.bodies.get(0)).containsExactly(1, 2, 3);
	}

	@Test
	void 올릴_때_받은_주소로_지운다() {
		String url = storage.upload(new byte[] {1}, "abc.jpg");

		storage.delete(url);

		assertThat(s3.deletes).hasSize(1);
		assertThat(s3.deletes.get(0).bucket()).isEqualTo("my-bucket");
		assertThat(s3.deletes.get(0).key()).isEqualTo("images/abc.jpg");
	}

	@Test
	void 이_버킷의_사진_주소가_아니면_지우지_않는다() {
		// 로컬 저장소를 쓰던 때의 주소, 다른 버킷, 사진 폴더 밖의 파일
		storage.delete("http://localhost:8080/files/abc.jpg");
		storage.delete("https://other-bucket.s3.ap-northeast-2.amazonaws.com/images/abc.jpg");
		storage.delete(BASE_URL + "/backup/db.sql");
		storage.delete(null);

		assertThat(s3.deletes).isEmpty();
	}

	@Test
	void 다른_폴더를_가리키는_파일_이름은_거절한다() {
		for (String fileName : new String[] {"../secret.jpg", "a/b.jpg", "a\\b.jpg", "", " "}) {
			assertThatThrownBy(() -> storage.upload(new byte[] {1}, fileName))
					.isInstanceOf(IllegalArgumentException.class);
		}
		assertThatThrownBy(() -> storage.delete(BASE_URL + "/images/../backup/db.sql"))
				.isInstanceOf(IllegalArgumentException.class);

		assertThat(s3.puts).isEmpty();
		assertThat(s3.deletes).isEmpty();
	}

	@Test
	void 폴더_이름이_비어_있으면_만들_수_없다() {
		assertThatThrownBy(() -> new S3ImageStorage(s3, "my-bucket", "/", BASE_URL))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void 주소를_따로_정하지_않으면_버킷의_기본_주소를_쓴다() {
		assertThat(S3StorageConfig.defaultBaseUrl("my-bucket", "ap-northeast-2")).isEqualTo(BASE_URL);
	}

	/** 요청을 받아 적기만 하는 가짜 S3. 실제 S3Client 의 나머지 기능은 쓰지 않는다. */
	private static class FakeS3Client implements S3Client {

		final List<PutObjectRequest> puts = new ArrayList<>();
		final List<byte[]> bodies = new ArrayList<>();
		final List<DeleteObjectRequest> deletes = new ArrayList<>();

		@Override
		public PutObjectResponse putObject(PutObjectRequest request, RequestBody body) {
			puts.add(request);
			try {
				bodies.add(body.contentStreamProvider().newStream().readAllBytes());
			}
			catch (IOException e) {
				throw new UncheckedIOException(e);
			}
			return PutObjectResponse.builder().build();
		}

		@Override
		public DeleteObjectResponse deleteObject(DeleteObjectRequest request) {
			deletes.add(request);
			return DeleteObjectResponse.builder().build();
		}

		@Override
		public String serviceName() {
			return "s3";
		}

		@Override
		public void close() {
			// 닫을 것이 없다.
		}
	}
}
