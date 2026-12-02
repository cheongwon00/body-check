package kr.co.body_check.inquiry.repository;

import kr.co.body_check.inquiry.domain.Inquiry;
import kr.co.body_check.inquiry.domain.InquiryStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InquiryRepository extends JpaRepository<Inquiry, Long> {

	/** 운영자 페이지의 상태별 문의 목록. */
	Page<Inquiry> findByStatus(InquiryStatus status, Pageable pageable);
}
