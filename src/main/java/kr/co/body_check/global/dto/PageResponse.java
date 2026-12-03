package kr.co.body_check.global.dto;

import java.util.List;
import org.springframework.data.domain.Page;

/**
 * 페이지 단위 목록 응답.
 *
 * Spring 의 Page 를 그대로 내려 주지 않고 필요한 값만 담는다
 * (Page 의 JSON 모양은 버전에 따라 바뀔 수 있어서 화면이 의존하면 위험하다).
 *
 * @param content       이 페이지의 항목들
 * @param page          현재 페이지 번호 (0부터)
 * @param size          한 페이지의 항목 수
 * @param totalElements 전체 항목 수
 * @param totalPages    전체 페이지 수
 */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

	public static <T> PageResponse<T> from(Page<T> page) {
		return new PageResponse<>(
				page.getContent(),
				page.getNumber(),
				page.getSize(),
				page.getTotalElements(),
				page.getTotalPages());
	}
}
