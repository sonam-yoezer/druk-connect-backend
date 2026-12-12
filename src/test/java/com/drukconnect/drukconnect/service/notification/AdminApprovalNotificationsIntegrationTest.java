package com.drukconnect.drukconnect.service.notification;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.drukconnect.drukconnect.entity.authentication.User;
import com.drukconnect.drukconnect.enums.authentication.*;
import com.drukconnect.drukconnect.repository.authentication.*;
import com.drukconnect.drukconnect.repository.notification.AdminApprovalEmailRepository;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:admin_mail_test;DB_CLOSE_DELAY=-1",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.jpa.hibernate.ddl-auto=create-drop",
      "spring.flyway.enabled=false",
      "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
      "app.mail.enabled=true",
      "app.mail.admin-notification-initial-delay-ms=600000",
      "app.sms.enabled=false"
    })
class AdminApprovalNotificationsIntegrationTest {
  @Autowired AdminApprovalNotifications notifications;
  @Autowired AdminApprovalEmailAttempt attempts;
  @Autowired AdminApprovalEmailRepository emails;
  @Autowired UserRepository users;
  @Autowired PlatformTransactionManager manager;
  @MockitoBean UserRoleRepository roles;
  @MockitoBean JavaMailSender sender;
  User admin;

  @BeforeEach
  void setup() {
    emails.deleteAll();
    admin = new User();
    admin.setFirstName("Admin");
    admin.setLastName("Test");
    admin.setEmail(UUID.randomUUID() + "@example.com");
    admin.setPhoneNumber(UUID.randomUUID().toString().substring(0, 18));
    admin.setPasswordHash("test");
    admin.setStatus(UserStatus.ACTIVE);
    admin.setAccessType(AccessTypeEnum.BUYER);
    users.saveAndFlush(admin);
    when(roles.findUsersByRoleCodeAndStatus("ADMIN", UserStatus.ACTIVE))
        .thenReturn(List.of(admin, admin));
    when(roles.findRoleCodesByUserId(admin.getId())).thenReturn(List.of("ADMIN"));
    when(sender.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));
  }

  @Test
  void submissionOnlyQueuesThenDeliversOneBrandedEmail() {
    notifications.enqueue("review:123", "New review", "Rating: 5", "/admin/reviews");
    notifications.enqueue("review:123", "New review", "Rating: 5", "/admin/reviews");
    assertEquals(1, emails.count());
    verify(sender, never()).send(any(MimeMessage.class));
    var e = emails.findAll().getFirst();
    assertTrue(e.getBody().contains("/admin/reviews"));
    attempts.deliver(e.getId());
    attempts.deliver(e.getId());
    verify(sender, times(1)).send(any(MimeMessage.class));
    assertNotNull(emails.findById(e.getId()).orElseThrow().getSentAt());
  }

  @Test
  void rolledBackSubmissionDoesNotQueueMail() {
    new TransactionTemplate(manager)
        .executeWithoutResult(
            tx -> {
              notifications.enqueue("scam:rollback", "New report", "Details", "/admin/reports");
              tx.setRollbackOnly();
            });
    assertEquals(0, emails.count());
    verify(sender, never()).send(any(MimeMessage.class));
  }

  @Test
  void failedDeliveryPersistsForRetryAndSucceedsLater() {
    notifications.enqueue("appeal:1", "New appeal", "Details", "/admin/appeals");
    var id = emails.findAll().getFirst().getId();
    doThrow(new MailSendException("temporary outage"))
        .doNothing()
        .when(sender)
        .send(any(MimeMessage.class));
    attempts.deliver(id);
    var failed = emails.findById(id).orElseThrow();
    assertEquals(1, failed.getAttempts());
    assertNull(failed.getSentAt());
    assertTrue(failed.getNextAttemptAt().isAfter(Instant.now()));
    attempts.deliver(id);
    verify(sender, times(1)).send(any(MimeMessage.class));
    failed.setNextAttemptAt(Instant.now().minusSeconds(1));
    emails.saveAndFlush(failed);
    attempts.deliver(id);
    assertNotNull(emails.findById(id).orElseThrow().getSentAt());
    assertEquals(2, emails.findById(id).orElseThrow().getAttempts());
  }

  @Test
  void removedAdminRoleCancelsPendingMail() {
    notifications.enqueue("withdrawal:1", "New withdrawal", "Details", "/admin/withdrawals");
    var id = emails.findAll().getFirst().getId();
    when(roles.findRoleCodesByUserId(admin.getId())).thenReturn(List.of("BUYER"));
    attempts.deliver(id);
    assertTrue(emails.findById(id).orElseThrow().isCancelled());
    verify(sender, never()).send(any(MimeMessage.class));
  }
}
