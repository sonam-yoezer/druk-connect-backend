package com.drukconnect.drukconnect.service.authentication;

import com.drukconnect.drukconnect.common.ApiException;
import com.drukconnect.drukconnect.dto.authentication.*;
import com.drukconnect.drukconnect.entity.authentication.*;
import com.drukconnect.drukconnect.enums.authentication.*;
import com.drukconnect.drukconnect.repository.authentication.*;
import com.drukconnect.drukconnect.security.AccessTokenValidator;
import com.drukconnect.drukconnect.util.PasswordResetEmailSender;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:password_reset_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "app.mail.enabled=false", "app.sms.enabled=false"
})
class PasswordResetIntegrationTest {
    @Autowired PasswordResetService service;
    @Autowired UserRepository users;
    @Autowired PasswordResetTokenRepository resets;
    @Autowired AuthSessionRepository sessions;
    @Autowired PasswordEncoder passwords;
    @Autowired AccessTokenValidator validator;
    @Autowired WebApplicationContext context;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;
    @MockitoBean PasswordResetEmailSender email;
    @MockitoBean AuditService audit;
    User user;
    MockMvc mvc;
    static final String OLD="OldSecretPassword123!", NEW="NewSecretPassword123!";
    @BeforeEach void setup() {
        user = account();
        mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }
    User account() {
        User value=new User(); value.setFirstName("Reset"); value.setLastName("Member");
        value.setEmail(UUID.randomUUID()+"@example.com"); value.setPhoneNumber(UUID.randomUUID().toString().substring(0,18));
        value.setAccessType(AccessTypeEnum.BUYER); value.setStatus(UserStatus.ACTIVE);
        value.setEmailVerifiedAt(Instant.now()); value.setPhoneVerifiedAt(Instant.now());
        value.setPasswordHash(passwords.encode(OLD)); return users.saveAndFlush(value);
    }
    String link() {
        service.request(new ForgotPasswordRequest(user.getEmail()),null);
        var token=ArgumentCaptor.forClass(String.class); verify(email).send(eq(user.getEmail()),token.capture());
        return token.getValue();
    }
    @Test void publicRequestIsGenericAndStoresOnlyHash() throws Exception {
        String known=mvc.perform(post("/api/v1/auth/forgot-password").contentType("application/json")
            .content("{\"email\":\""+user.getEmail()+"\"}")).andExpect(status().isOk())
            .andExpect(header().string("Cache-Control","no-store")).andReturn().getResponse().getContentAsString();
        String unknown=mvc.perform(post("/api/v1/auth/forgot-password").contentType("application/json")
            .content("{\"email\":\"missing@example.com\"}")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(known,unknown);
        var token=ArgumentCaptor.forClass(String.class); verify(email).send(eq(user.getEmail()),token.capture());
        assertEquals(43,token.getValue().length());
        var stored=resets.findByUserId(user.getId()).orElseThrow();
        assertEquals(64,stored.getTokenHash().length()); assertNotEquals(token.getValue(),stored.getTokenHash());
        assertTrue(stored.getExpiresAt().isAfter(Instant.now().plusSeconds(14*60)));
    }
    @Test void validResetChangesPasswordAndCannotBeReplayed() throws Exception {
        String token=link();
        mvc.perform(post("/api/v1/auth/reset-password").contentType("application/json")
            .content("{\"token\":\""+token+"\",\"newPassword\":\""+NEW+"\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.message").value("Password reset successfully. Sign in with your new password."));
        var stored=users.findById(user.getId()).orElseThrow();
        assertTrue(passwords.matches(NEW,stored.getPasswordHash())); assertFalse(passwords.matches(OLD,stored.getPasswordHash()));
        assertNotNull(resets.findByUserId(user.getId()).orElseThrow().getConsumedAt());
        assertEquals("INVALID_RESET_LINK",assertThrows(ApiException.class,()->service.reset(new ResetPasswordRequest(token,"AnotherPassword123!"),null)).getCode());
        mvc.perform(post("/api/v1/auth/login").contentType("application/json")
            .content("{\"identifier\":\""+user.getEmail()+"\",\"password\":\""+NEW+"\"}"))
            .andExpect(status().isOk());
    }
    @Test void resetRevokesExistingAccessAndRefreshSessionsButNotOtherUsers() {
        AuthSession session=session(user); AuthSession other=session(account());
        Jwt jwt=Jwt.withTokenValue("test").header("alg","none").subject(user.getId().toString()).claim("jti",session.getCurrentAccessJti())
            .claim("type","access").claim("sid",session.getId().toString()).build();
        assertFalse(validator.validate(jwt).hasErrors());
        service.reset(new ResetPasswordRequest(link(),NEW),null);
        assertTrue(sessions.findByIdAndRevokedAtIsNull(session.getId()).isEmpty());
        assertEquals(Boolean.TRUE,new org.springframework.transaction.support.TransactionTemplate(transactions).execute(status -> sessions.findByRefreshTokenHashAndRevokedAtIsNull(session.getRefreshTokenHash()).isEmpty()));
        assertTrue(validator.validate(jwt).hasErrors());
        assertTrue(sessions.findByIdAndRevokedAtIsNull(other.getId()).isPresent());
    }
    @Test void resendHasCooldownAndReusesOneRowWhileInvalidatingOldLink() {
        String first=link(); var stored=resets.findByUserId(user.getId()).orElseThrow(); UUID id=stored.getId();
        service.request(new ForgotPasswordRequest(user.getEmail()),null); verify(email).send(anyString(),anyString());
        stored.setRequestedAt(Instant.now().minusSeconds(61)); resets.saveAndFlush(stored);
        service.request(new ForgotPasswordRequest(user.getEmail().toUpperCase()),null);
        var tokens=ArgumentCaptor.forClass(String.class); verify(email,times(2)).send(eq(user.getEmail()),tokens.capture());
        assertEquals(id,resets.findByUserId(user.getId()).orElseThrow().getId());
        assertThrows(ApiException.class,()->service.reset(new ResetPasswordRequest(first,NEW),null));
        service.reset(new ResetPasswordRequest(tokens.getAllValues().get(1),NEW),null);
    }
    @Test void expiredLinkAndChangedEmailCannotResetPassword() {
        String token=link(); var stored=resets.findByUserId(user.getId()).orElseThrow();
        stored.setExpiresAt(Instant.now().minusSeconds(1)); resets.saveAndFlush(stored);
        assertThrows(ApiException.class,()->service.reset(new ResetPasswordRequest(token,NEW),null));
        stored.setExpiresAt(Instant.now().plusSeconds(900)); resets.saveAndFlush(stored);
        user.setEmail(UUID.randomUUID()+"@example.com"); users.saveAndFlush(user);
        assertThrows(ApiException.class,()->service.reset(new ResetPasswordRequest(token,NEW),null));
        assertTrue(passwords.matches(OLD,users.findById(user.getId()).orElseThrow().getPasswordHash()));
    }
    @Test void suspendedAccountsCannotUseResetToRegainAccess() {
        String token=link(); user.setStatus(UserStatus.SUSPENDED); users.saveAndFlush(user);
        assertThrows(ApiException.class,()->service.reset(new ResetPasswordRequest(token,NEW),null));
        assertEquals(UserStatus.SUSPENDED,users.findById(user.getId()).orElseThrow().getStatus());
    }
    @Test void failedDeliveryDoesNotInvalidatePreviouslyDeliveredLink() {
        String token=link(); var stored=resets.findByUserId(user.getId()).orElseThrow(); String hash=stored.getTokenHash();
        stored.setRequestedAt(Instant.now().minusSeconds(61)); resets.saveAndFlush(stored);
        doThrow(new IllegalStateException("SMTP down")).when(email).send(anyString(),anyString());
        assertDoesNotThrow(()->service.request(new ForgotPasswordRequest(user.getEmail()),null));
        assertEquals(hash,resets.findByUserId(user.getId()).orElseThrow().getTokenHash());
        service.reset(new ResetPasswordRequest(token,NEW),null);
    }
    @Test void invalidPayloadAndUnknownTokensAreRejected() throws Exception {
        mvc.perform(post("/api/v1/auth/forgot-password").contentType("application/json").content("{\"email\":\"invalid\"}"))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/auth/reset-password").contentType("application/json")
            .content("{\"token\":\""+"a".repeat(43)+"\",\"newPassword\":\"short\"}"))
            .andExpect(status().isBadRequest());
        assertThrows(ApiException.class,()->service.reset(new ResetPasswordRequest("a".repeat(43),NEW),null));
        String token=link();
        assertThrows(ApiException.class,()->service.reset(new ResetPasswordRequest(token,"界".repeat(25)),null));
        assertNull(resets.findByUserId(user.getId()).orElseThrow().getConsumedAt());
    }
    @Test void concurrentUseOfOneLinkOnlySucceedsOnce() throws Exception {
        String token=link();
        try(var pool=Executors.newFixedThreadPool(2)) {
            Callable<Boolean> reset=()->{try {service.reset(new ResetPasswordRequest(token,NEW),null);return true;}catch(ApiException invalid){return false;}};
            Future<Boolean> a=pool.submit(reset),b=pool.submit(reset);
            assertNotEquals(a.get(15,TimeUnit.SECONDS),b.get(15,TimeUnit.SECONDS));
        }
        assertTrue(passwords.matches(NEW,users.findById(user.getId()).orElseThrow().getPasswordHash()));
    }
    AuthSession session(User owner) {
        AuthSession value=new AuthSession(); value.setUser(owner); value.setCurrentAccessJti(UUID.randomUUID().toString());
        value.setRefreshTokenHash(UUID.randomUUID().toString().replace("-","")+UUID.randomUUID().toString().replace("-",""));
        value.setAccessExpiresAt(Instant.now().plusSeconds(600)); value.setRefreshExpiresAt(Instant.now().plusSeconds(3600));
        return sessions.saveAndFlush(value);
    }
}
