package kr.co.body_check.global.config;

import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 로컬 폴더에 저장한 사진을 /files/** 주소로 내보낸다.
 * 저장소를 R2 나 S3 로 옮기면 이 설정은 필요 없어진다.
 */
@Configuration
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
