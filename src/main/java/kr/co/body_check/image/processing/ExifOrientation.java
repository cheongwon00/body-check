package kr.co.body_check.image.processing;

/**
 * JPEG 안의 EXIF 에서 "회전 방향(Orientation)" 값만 읽는다.
 *
 * 폰 사진은 픽셀을 눕힌 채 저장하고 "90도 돌려서 보여 달라"는 값을 EXIF 에 적어 두는 경우가 많다.
 * 우리는 저장할 때 EXIF 를 통째로 버리므로(위치 정보 제거), 버리기 전에 이 값을 읽어 픽셀을 직접 돌려 둔다.
 */
final class ExifOrientation {

	private static final int NORMAL = 1;

	private ExifOrientation() {
	}

	/**
	 * @return 1~8. 읽을 수 없거나 값이 없으면 1(그대로).
	 */
	static int read(byte[] jpeg) {
		try {
			return doRead(jpeg);
		}
		catch (RuntimeException e) {
			// 깨진 EXIF 는 무시한다. 회전 정보가 없을 뿐 사진 자체는 쓸 수 있다.
			return NORMAL;
		}
	}

	private static int doRead(byte[] b) {
		int pos = 2; // FF D8 다음부터
		while (pos + 4 <= b.length) {
			if ((b[pos] & 0xFF) != 0xFF) {
				return NORMAL;
			}
			int marker = b[pos + 1] & 0xFF;
			if (marker == 0xFF) { // 채움 바이트
				pos++;
				continue;
			}
			if (marker == 0xD8 || marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) {
				pos += 2; // 길이가 없는 마커
				continue;
			}
			if (marker == 0xDA || marker == 0xD9) {
				return NORMAL; // 이미지 데이터 시작 또는 끝
			}
			int segmentLength = u16(b, pos + 2, true);
			if (marker == 0xE1 && segmentLength >= 8 && isExifHeader(b, pos + 4)) {
				int tiffStart = pos + 10;
				int tiffEnd = Math.min(b.length, pos + 2 + segmentLength);
				return readFromTiff(b, tiffStart, tiffEnd);
			}
			pos += 2 + segmentLength;
		}
		return NORMAL;
	}

	private static boolean isExifHeader(byte[] b, int at) {
		return at + 6 <= b.length
				&& b[at] == 'E' && b[at + 1] == 'x' && b[at + 2] == 'i' && b[at + 3] == 'f'
				&& b[at + 4] == 0 && b[at + 5] == 0;
	}

	private static int readFromTiff(byte[] b, int start, int end) {
		if (start + 8 > end) {
			return NORMAL;
		}
		boolean bigEndian;
		if (b[start] == 'M' && b[start + 1] == 'M') {
			bigEndian = true;
		}
		else if (b[start] == 'I' && b[start + 1] == 'I') {
			bigEndian = false;
		}
		else {
			return NORMAL;
		}
		if (u16(b, start + 2, bigEndian) != 42) {
			return NORMAL;
		}
		long ifdOffset = u32(b, start + 4, bigEndian);
		if (ifdOffset < 8 || start + ifdOffset + 2 > end) {
			return NORMAL;
		}
		int ifd = (int) (start + ifdOffset);
		int entryCount = u16(b, ifd, bigEndian);
		for (int i = 0; i < entryCount; i++) {
			int entry = ifd + 2 + i * 12;
			if (entry + 12 > end) {
				return NORMAL;
			}
			if (u16(b, entry, bigEndian) == 0x0112) { // Orientation 태그
				int value = u16(b, entry + 8, bigEndian);
				return (value >= 1 && value <= 8) ? value : NORMAL;
			}
		}
		return NORMAL;
	}

	private static int u16(byte[] b, int at, boolean bigEndian) {
		int hi = b[at] & 0xFF;
		int lo = b[at + 1] & 0xFF;
		return bigEndian ? (hi << 8) | lo : (lo << 8) | hi;
	}

	private static long u32(byte[] b, int at, boolean bigEndian) {
		long b0 = b[at] & 0xFF;
		long b1 = b[at + 1] & 0xFF;
		long b2 = b[at + 2] & 0xFF;
		long b3 = b[at + 3] & 0xFF;
		return bigEndian ? (b0 << 24) | (b1 << 16) | (b2 << 8) | b3 : (b3 << 24) | (b2 << 16) | (b1 << 8) | b0;
	}
}
