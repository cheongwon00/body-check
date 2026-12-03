package kr.co.body_check.inquiry.service;

import kr.co.body_check.global.exception.BusinessException;
import kr.co.body_check.global.exception.ErrorCode;
import kr.co.body_check.inquiry.domain.Inquiry;
import kr.co.body_check.inquiry.dto.InquiryCreateResponse;
import kr.co.body_check.inquiry.repository.InquiryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InquiryService {

	/** 문의 내용의 최대 글자 수 */
	static final int MAX_CONTENT_LENGTH = 1000;

	private final InquiryRepository inquiryRepository;

	public InquiryService(InquiryRepository inquiryRepository) {
		this.inquiryRepository = inquiryRepository;
	}

	/**
	 * 문의를 남긴다. 로그인 없이 누구나 쓸 수 있고, 답변은 하지 않는다 (운영자가 읽고 처리 상태만 바꾼다).
	 * 앞뒤 공백은 잘라 내고, 내용이 비었거나 너무 길면 거절한다.
	 */
	@Transactional
	public InquiryCreateResponse create(String rawContent) {
		String content = (rawContent == null) ? "" : rawContent.strip();
		if (content.isEmpty() || content.length() > MAX_CONTENT_LENGTH) {
			throw new BusinessException(ErrorCode.INVALID_INQUIRY);
		}
		Inquiry saved = inquiryRepository.save(Inquiry.create(content));
		return new InquiryCreateResponse(saved.getId());
	}
}
