package kr.co.body_check.image.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 서버의 폴더에 사진을 저장한다. 내 컴퓨터와 테스트에서 쓰는 구현 (운영 서버는 S3ImageStorage).
 * 저장한 파일은 StorageWebConfig 가 /files/** 주소로 내보낸다.
 *
 * app.storage.type 이 local 이거나 정해지지 않았을 때만 켜진다.
 */
@Component
@ConditionalOnProperty(name = "app.storage.type", havingValue = "local", matchIfMissing = true)
public class LocalImageStorage implements ImageStorage {

	private final Path root;
	private final String baseUrl;

	public LocalImageStorage(
			@Value("${app.storage.local.dir}") String dir,
			@Value("${app.storage.local.base-url}") String baseUrl) {
		this.root = Path.of(dir).toAbsolutePath().normalize();
		this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
		try {
			Files.createDirectories(root);
		}
		catch (IOException e) {
			throw new UncheckedIOException("cannot create image directory: " + root, e);
		}
	}

	@Override
	public String upload(byte[] content, String fileName) {
		Path target = resolveInsideRoot(fileName);
		try {
			// CREATE_NEW: 같은 이름이 이미 있으면 덮어쓰지 않고 실패한다.
			Files.write(target, content, StandardOpenOption.CREATE_NEW);
		}
		catch (IOException e) {
			throw new UncheckedIOException("failed to store image", e);
		}
		return baseUrl + "/" + fileName;
	}

	@Override
	public void delete(String imageUrl) {
		String fileName = imageUrl.substring(imageUrl.lastIndexOf('/') + 1);
		try {
			Files.deleteIfExists(resolveInsideRoot(fileName));
		}
		catch (IOException e) {
			throw new UncheckedIOException("failed to delete image", e);
		}
	}

	/** 저장 폴더 밖을 가리키는 이름(../ 등)은 거절한다. */
	private Path resolveInsideRoot(String fileName) {
		Path target = root.resolve(fileName).normalize();
		if (!target.startsWith(root) || target.equals(root)) {
			throw new IllegalArgumentException("invalid file name");
		}
		return target;
	}
}
