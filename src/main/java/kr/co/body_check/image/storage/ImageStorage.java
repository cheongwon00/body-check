package kr.co.body_check.image.storage;

/**
 * 사진 파일을 보관하는 곳. 지금은 서버 폴더(LocalImageStorage)에 저장하고,
 * 나중에 R2 나 S3 로 바꿀 때는 이 인터페이스의 구현만 새로 만들면 된다.
 */
public interface ImageStorage {

	/**
	 * @param content  저장할 파일 내용
	 * @param fileName 서버가 만든 파일 이름 (예: 3f2a...c1.jpg)
	 * @return 화면에서 사진을 불러올 주소
	 */
	String upload(byte[] content, String fileName);

	/**
	 * @param imageUrl upload 가 돌려준 주소
	 */
	void delete(String imageUrl);
}
