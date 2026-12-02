package kr.co.body_check.image.processing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import kr.co.body_check.global.exception.BusinessException;
import kr.co.body_check.global.exception.ErrorCode;
import org.junit.jupiter.api.Test;

class ImageProcessorTest {

	private final ImageProcessor processor = new ImageProcessor();

	@Test
	void 큰_사진은_긴_변을_1080으로_줄여_JPEG으로_만든다() throws IOException {
		byte[] result = processor.process(image("png", 3000, 2000, BufferedImage.TYPE_INT_RGB));

		assertThat(ImageFormat.detect(result)).isEqualTo(ImageFormat.JPEG);
		BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(result));
		assertThat(decoded.getWidth()).isEqualTo(1080);
		assertThat(decoded.getHeight()).isEqualTo(720);
	}

	@Test
	void 작은_사진은_키우지_않는다() throws IOException {
		byte[] result = processor.process(image("jpg", 300, 200, BufferedImage.TYPE_INT_RGB));

		BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(result));
		assertThat(decoded.getWidth()).isEqualTo(300);
		assertThat(decoded.getHeight()).isEqualTo(200);
	}

	@Test
	void 투명한_PNG는_흰_배경으로_바뀐다() throws IOException {
		byte[] result = processor.process(image("png", 100, 100, BufferedImage.TYPE_INT_ARGB));

		BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(result));
		assertThat(decoded.getRGB(50, 50) & 0xFFFFFF).isEqualTo(0xFFFFFF);
	}

	@Test
	void 이미지가_아닌_파일은_거절한다() {
		byte[] html = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);

		assertThatThrownBy(() -> processor.process(html))
				.isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(ErrorCode.UNSUPPORTED_IMAGE_TYPE);
	}

	@Test
	void 앞부분만_JPEG처럼_꾸민_파일은_거절한다() {
		byte[] fake = new byte[200];
		fake[0] = (byte) 0xFF;
		fake[1] = (byte) 0xD8;
		fake[2] = (byte) 0xFF;

		assertThatThrownBy(() -> processor.process(fake))
				.isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(ErrorCode.INVALID_IMAGE);
	}

	private byte[] image(String format, int width, int height, int type) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(width, height, type), format, out);
		return out.toByteArray();
	}
}
