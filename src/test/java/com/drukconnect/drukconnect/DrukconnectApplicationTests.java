package com.drukconnect.drukconnect;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
 "spring.datasource.url=jdbc:h2:mem:application_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
 "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
 "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
 "spring.flyway.enabled=false", "app.mail.enabled=false", "app.sms.enabled=false"
})
class DrukconnectApplicationTests {

	@Test
	void contextLoads() {
	}

}
