package kr.co.body_check.admin.repository;

import java.util.Optional;
import kr.co.body_check.admin.domain.Admin;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminRepository extends JpaRepository<Admin, Long> {

	Optional<Admin> findByLoginId(String loginId);
}
