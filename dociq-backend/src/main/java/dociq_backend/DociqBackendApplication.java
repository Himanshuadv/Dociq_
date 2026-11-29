package dociq_backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;


// JPA auditing lives in config/JpaConfig so web-only test slices (@WebMvcTest) can start without JPA.
@SpringBootApplication(scanBasePackages = "dociq_backend")
@EnableAsync
@EnableScheduling
public class DociqBackendApplication {
	public static void main(String[] args) {
		SpringApplication.run(DociqBackendApplication.class, args);
	}
}
