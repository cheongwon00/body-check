package kr.co.body_check.image.storage;

/**
 * 사진 파일을 보관하는 곳. 구현이 두 가지 있고 설정(app.storage.type)으로 고른다.
 * - local: 서버 폴더 (LocalImageStorage). 내 컴퓨터와 테스트용
 * - s3: AWS S3 버킷 (S3ImageStorage). 운영 서버용
 *
 * 사진을 쓰는 쪽(ImageService 등)은 이 인터페이스만 알고, 실제로 어디에 저장되는지는 모른다.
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
