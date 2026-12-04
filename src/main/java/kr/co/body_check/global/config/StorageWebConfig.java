package kr.co.body_check.global.config;

import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 로컬 폴더에 저장한 사진을 /files/** 주소로 내보낸다.
 * 저장소가 S3 일 때는 화면이 S3 에서 직접 받아 가므로 이 설정은 꺼진다.
 */
@Configuration
@ConditionalOnProperty(name = "app.storage.type", havingValue = "local", matchIfMissing = true)
public class StorageWebConfig implements WebMvcConfigurer {

	private final String location;

	public StorageWebConfig(@Value("${app.storage.local.dir}") String dir) {
		String absolute = Path.of(dir).toAbsolutePath().normalize().toString().replace('\\', '/');
		this.location = "file:" + absolute + "/";
	}

	@Override
	public void addResourceHandlers(ResourceHandlerRegistry registry) {
		registry.addResourceHandler("/files/**").addResourceLocations(location);
	}
}
