package com.drukconnect.drukconnect.util;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.drukconnect.drukconnect.config.AppProperties;
import com.drukconnect.drukconnect.entity.authentication.*;
import com.drukconnect.drukconnect.entity.listing.Listing;
import com.drukconnect.drukconnect.enums.authentication.AccessTypeEnum;
import com.drukconnect.drukconnect.repository.authentication.UserRepository;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.Duration;
import java.util.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

class EmailAudienceTest {
  JavaMailSender mail;
  AppProperties props;

  @BeforeEach
  void setup() {
    mail = mock(JavaMailSender.class);
    when(mail.createMimeMessage())
        .thenAnswer(i -> new MimeMessage(Session.getInstance(new Properties())));
    props =
        new AppProperties(
            null,
            null,
            new AppProperties.Otp(Duration.ofMinutes(5), Duration.ofSeconds(60), 5, 6, "test"),
            new AppProperties.Mail(true, "team@example.com"),
            null,
            new AppProperties.Vouch(
                "https://example.com/sign-up", null, "https://api.example.com", null));
  }

  User user(AccessTypeEnum type) {
    var u = new User();
    u.setId(UUID.randomUUID());
    u.setAccessType(type);
    u.setEmail(UUID.randomUUID() + "@example.com");
    u.setFirstName("Member");
    u.setLastName("Test");
    return u;
  }

  List<MimeMessage> sent(int n) {
    var c = ArgumentCaptor.forClass(MimeMessage.class);
    verify(mail, times(n)).send(c.capture());
    return c.getAllValues();
  }

  void assertAudience(MimeMessage m, EmailAudience expected) {
    assertTrue(EmailTestContent.html(m).contains(expected.slogan()));
    assertTrue(EmailTestContent.plain(m).contains(expected.slogan()));
    assertEquals(1, EmailTestContent.logoCount(m));
    assertFalse(EmailTestContent.html(m).contains("Your community. Your marketplace."));
    assertFalse(
        EmailTestContent.html(m)
            .contains(
                expected == EmailAudience.LISTER
                    ? EmailAudience.GENERAL.slogan()
                    : EmailAudience.LISTER.slogan()));
  }

  @Test
  void generalMessagesUseMainSloganInBothAlternatives() {
    var m = new SimpleMailMessage();
    m.setTo("admin@example.com");
    m.setFrom("team@example.com");
    m.setSubject("Admin approval needed");
    m.setText("A new submission needs your attention.");
    BrandedEmail.sendText(mail, m);
    assertAudience(sent(1).getFirst(), EmailAudience.GENERAL);
  }

  @Test
  void listerVouchSuccessUsesListerSloganButBuyerReviewInvitationUsesMainSlogan() {
    var lister = user(AccessTypeEnum.LISTER);
    var buyer = user(AccessTypeEnum.BUYER);
    new VouchSuccessEmailSender(mail, props).send(lister, buyer, 3);
    var listing = new Listing();
    listing.setListingTitle("Community cooking");
    new ReviewRequestEmailSender(mail, "team@example.com", true)
        .send(buyer, lister, listing, "https://example.com/review");
    var messages = sent(2);
    assertAudience(messages.get(0), EmailAudience.LISTER);
    assertAudience(messages.get(1), EmailAudience.GENERAL);
  }

  @Test
  void existingListerGetsListerSloganInOtpAndResetEmails() {
    var users = mock(UserRepository.class);
    var lister = user(AccessTypeEnum.LISTER);
    when(users.findByEmailIgnoreCase(lister.getEmail())).thenReturn(Optional.of(lister));
    new SmtpEmailOtpSender(mail, props, users).send(lister.getEmail(), "123456");
    new PasswordResetEmailSender(mail, "team@example.com", "https://example.com", true, users)
        .send(lister.getEmail(), "reset-token");
    for (var m : sent(2)) assertAudience(m, EmailAudience.LISTER);
  }

  @Test
  void unregisteredVerificationUsesMainSlogan() {
    var users = mock(UserRepository.class);
    when(users.findByEmailIgnoreCase("new@example.com")).thenReturn(Optional.empty());
    new SmtpEmailOtpSender(mail, props, users).send("new@example.com", "123456");
    assertAudience(sent(1).getFirst(), EmailAudience.GENERAL);
  }
}
