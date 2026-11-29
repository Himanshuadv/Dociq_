package dociq_backend.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Turns on JPA auditing (fills @CreatedDate / @LastModifiedDate).
 * Kept out of the main application class: test slices such as @WebMvcTest
 * read the main class, and auditing there fails them with
 * "JPA metamodel must not be empty".
 */
@Configuration
@EnableJpaAuditing
public class JpaConfig {
}
