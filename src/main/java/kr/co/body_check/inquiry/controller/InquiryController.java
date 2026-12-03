package kr.co.body_check.inquiry.controller;

import kr.co.body_check.inquiry.dto.InquiryCreateRequest;
import kr.co.body_check.inquiry.dto.InquiryCreateResponse;
import kr.co.body_check.inquiry.service.InquiryService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/inquiries")
public class InquiryController {

	private final InquiryService inquiryService;

	public InquiryController(InquiryService inquiryService) {
		this.inquiryService = inquiryService;
	}

	/**
	 * 문의 남기기. 예: POST /api/inquiries  본문 {"content": "문의 내용"}
	 */
	@PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<InquiryCreateResponse> create(@RequestBody InquiryCreateRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(inquiryService.create(request.content()));
	}
}
