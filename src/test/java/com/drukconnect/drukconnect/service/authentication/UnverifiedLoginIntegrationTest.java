package com.drukconnect.drukconnect.service.authentication;

import com.drukconnect.drukconnect.entity.authentication.User;
import com.drukconnect.drukconnect.enums.authentication.AccessTypeEnum;
import com.drukconnect.drukconnect.enums.authentication.UserStatus;
import com.drukconnect.drukconnect.repository.authentication.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Someone who signed up but never entered their email code must be able to finish from the sign-in page.
 * The login error therefore names the account (only after the password is right) so the client can
 * call resend-otp and verify-otp, which both need the user id.
 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:unverified_login_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "app.mail.enabled=false", "app.sms.enabled=false", "app.auth.require-email-otp=true"
})
class UnverifiedLoginIntegrationTest {
    static final String PASSWORD = "CorrectPassword123!";

    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwords;
    @Autowired WebApplicationContext context;
    @MockitoBean AuditService audit;

    MockMvc mvc;
    User user;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        User value = new User();
        value.setFirstName("Pending");
        value.setLastName("Member");
        value.setEmail(UUID.randomUUID() + "@example.com");
        value.setPhoneNumber(UUID.randomUUID().toString().substring(0, 18));
        value.setAccessType(AccessTypeEnum.BUYER);
        value.setStatus(UserStatus.PENDING_VERIFICATION);
        value.setPasswordHash(passwords.encode(PASSWORD));
        user = users.saveAndFlush(value);
    }

    private String body(String password) {
        return "{\"identifier\":\"" + user.getEmail() + "\",\"password\":\"" + password + "\"}";
    }

    @Test
    void correctPasswordOnUnverifiedEmailReturnsTheAccountToVerify() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType("application/json").content(body(PASSWORD)))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"))
            .andExpect(jsonPath("$.details.userId").value(user.getId().toString()))
            .andExpect(jsonPath("$.details.email").value(user.getEmail()));
    }

    @Test
    void wrongPasswordRevealsNothingAboutTheAccount() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType("application/json").content(body("WrongPassword123!")))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"))
            .andExpect(jsonPath("$.details").doesNotExist());
    }
}
