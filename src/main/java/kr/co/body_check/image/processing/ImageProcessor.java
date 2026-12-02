package kr.co.body_check.image.processing;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import kr.co.body_check.global.exception.BusinessException;
import kr.co.body_check.global.exception.ErrorCode;
import org.springframework.stereotype.Component;

/**
 * 업로드된 파일을 검사하고, 저장용 JPEG 으로 다시 만든다.
 *
 * 1. 파일 앞부분의 고유 바이트로 형식 확인 (JPEG, PNG, WebP 만 허용)
 * 2. 실제로 이미지로 읽히는지 확인 (읽히지 않으면 거절)
 * 3. 회전 정보를 픽셀에 반영
 * 4. 긴 변을 MAX_SIDE 이하로 줄임
 * 5. 새 JPEG 으로 저장
 *
 * 5번에서 픽셀만 새로 쓰기 때문에 원본의 EXIF(촬영 위치, 기기 정보 등)는 결과물에 남지 않는다.
 */
@Component
public class ImageProcessor {

	/** 저장할 사진의 긴 변 최대 길이(px) */
	static final int MAX_SIDE = 1080;

	/** 읽기를 허용하는 최대 픽셀 수. 작은 파일로 위장한 초대형 이미지가 메모리를 다 쓰는 것을 막는다. */
	static final long MAX_PIXELS = 50_000_000L;

	static final float JPEG_QUALITY = 0.85f;

	/**
	 * @param original 사용자가 올린 파일 내용
	 * @return 저장용 JPEG 바이트
	 */
	public byte[] process(byte[] original) {
		ImageFormat format = ImageFormat.detect(original);
		if (format == null) {
			throw new BusinessException(ErrorCode.UNSUPPORTED_IMAGE_TYPE);
		}

		BufferedImage decoded = decode(original);
		int orientation = (format == ImageFormat.JPEG) ? ExifOrientation.read(original) : 1;

		BufferedImage upright = toUprightRgb(decoded, orientation);
		BufferedImage resized = shrinkToFit(upright, MAX_SIDE);
		return encodeJpeg(resized);
	}

	private BufferedImage decode(byte[] bytes) {
		try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
			Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
			if (!readers.hasNext()) {
				throw new BusinessException(ErrorCode.INVALID_IMAGE);
			}
			ImageReader reader = readers.next();
			try {
				reader.setInput(input, true, true);
				long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
				if (pixels <= 0 || pixels > MAX_PIXELS) {
					throw new BusinessException(ErrorCode.INVALID_IMAGE);
				}
				BufferedImage image = reader.read(0);
				if (image == null) {
					throw new BusinessException(ErrorCode.INVALID_IMAGE);
				}
				return image;
			}
			finally {
				reader.dispose();
			}
		}
		catch (BusinessException e) {
			throw e;
		}
		catch (IOException | RuntimeException e) {
			// 앞부분만 이미지처럼 꾸민 파일, 깨진 파일
			throw new BusinessException(ErrorCode.INVALID_IMAGE);
		}
	}

	/**
	 * 회전 정보를 반영하고, 투명한 부분은 흰색으로 채운 RGB 이미지로 바꾼다 (JPEG 은 투명을 표현하지 못한다).
	 */
	private BufferedImage toUprightRgb(BufferedImage source, int orientation) {
		int w = source.getWidth();
		int h = source.getHeight();
		boolean swapSides = orientation >= 5;
		BufferedImage target = new BufferedImage(swapSides ? h : w, swapSides ? w : h, BufferedImage.TYPE_INT_RGB);

		AffineTransform t = new AffineTransform();
		switch (orientation) {
			case 2 -> { t.scale(-1, 1); t.translate(-w, 0); }
			case 3 -> { t.translate(w, h); t.rotate(Math.PI); }
			case 4 -> { t.scale(1, -1); t.translate(0, -h); }
			case 5 -> { t.rotate(-Math.PI / 2); t.scale(-1, 1); }
			case 6 -> { t.translate(h, 0); t.rotate(Math.PI / 2); }
			case 7 -> { t.scale(-1, 1); t.translate(-h, 0); t.translate(0, w); t.rotate(3 * Math.PI / 2); }
			case 8 -> { t.translate(0, w); t.rotate(3 * Math.PI / 2); }
			default -> { }
		}

		Graphics2D g = target.createGraphics();
		try {
			g.setColor(Color.WHITE);
			g.fillRect(0, 0, target.getWidth(), target.getHeight());
			g.drawImage(source, t, null);
		}
		finally {
			g.dispose();
		}
		return target;
	}

	/**
	 * 긴 변이 maxSide 를 넘으면 비율을 유지하며 줄인다. 작은 사진은 키우지 않는다.
	 * 한 번에 크게 줄이면 계단 현상이 생겨서, 절반씩 여러 번 줄인다.
	 */
	private BufferedImage shrinkToFit(BufferedImage source, int maxSide) {
		int w = source.getWidth();
		int h = source.getHeight();
		int longSide = Math.max(w, h);
		if (longSide <= maxSide) {
			return source;
		}
		double ratio = (double) maxSide / longSide;
		int targetW = Math.max(1, (int) Math.round(w * ratio));
		int targetH = Math.max(1, (int) Math.round(h * ratio));

		BufferedImage current = source;
		while (current.getWidth() / 2 >= targetW && current.getHeight() / 2 >= targetH) {
			current = draw(current, current.getWidth() / 2, current.getHeight() / 2);
		}
		if (current.getWidth() != targetW || current.getHeight() != targetH) {
			current = draw(current, targetW, targetH);
		}
		return current;
	}

	private BufferedImage draw(BufferedImage source, int width, int height) {
		BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = target.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
			g.drawImage(source, 0, 0, width, height, null);
		}
		finally {
			g.dispose();
		}
		return target;
	}

	private byte[] encodeJpeg(BufferedImage image) {
		Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpg");
		if (!writers.hasNext()) {
			throw new IllegalStateException("JPEG writer not available");
		}
		ImageWriter writer = writers.next();
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ImageOutputStream output = ImageIO.createImageOutputStream(bytes)) {
			ImageWriteParam param = writer.getDefaultWriteParam();
			param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			param.setCompressionQuality(JPEG_QUALITY);
			writer.setOutput(output);
			// 메타데이터 자리에 null 을 넘긴다: 픽셀만 저장하고 EXIF 등은 쓰지 않는다.
			writer.write(null, new IIOImage(image, null, null), param);
		}
		catch (IOException e) {
			throw new IllegalStateException("failed to encode JPEG", e);
		}
		finally {
			writer.dispose();
		}
		return bytes.toByteArray();
	}
}
