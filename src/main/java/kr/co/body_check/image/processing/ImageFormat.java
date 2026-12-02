package kr.co.body_check.image.processing;

/**
 * 허용하는 이미지 형식. 파일 이름(확장자)이 아니라 파일 앞부분의 고유 바이트로 판별한다.
 */
public enum ImageFormat {
	JPEG, PNG, WEBP;

	/**
	 * @return 허용 형식이면 그 형식, 아니면 null
	 */
	public static ImageFormat detect(byte[] b) {
		if (b == null || b.length < 12) {
			return null;
		}
		// JPEG: FF D8 FF
		if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
			return JPEG;
		}
		// PNG: 89 'P' 'N' 'G' 0D 0A 1A 0A
		if ((b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
				&& b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
			return PNG;
		}
		// WebP: 'RIFF' + 크기 4바이트 + 'WEBP'
		if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
				&& b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
			return WEBP;
		}
		return null;
	}
}
