package kr.co.body_check.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * @CreatedDate 가 동작하도록 JPA Auditing 을 켠다.
 */
@Configuration
@EnableJpaAuditing
public class JpaAuditingConfig {
}
