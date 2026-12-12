package com.drukconnect.drukconnect.service.notification;

import com.drukconnect.drukconnect.enums.authentication.UserStatus;
import com.drukconnect.drukconnect.repository.authentication.*;
import com.drukconnect.drukconnect.repository.notification.AdminApprovalEmailRepository;
import com.drukconnect.drukconnect.util.*;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class AdminApprovalEmailAttempt {
  private final AdminApprovalEmailRepository emails;
  private final UserRepository users;
  private final UserRoleRepository roles;
  private final JavaMailSender sender;

  @Value("${app.mail.from}")
  private String from;

  public AdminApprovalEmailAttempt(
      AdminApprovalEmailRepository emails,
      UserRepository users,
      UserRoleRepository roles,
      JavaMailSender sender) {
    this.emails = emails;
    this.users = users;
    this.roles = roles;
    this.sender = sender;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void deliver(UUID id) {
    var e = emails.lock(id).orElse(null);
    Instant now = Instant.now();
    if (e == null || e.isCancelled() || e.getSentAt() != null || e.getNextAttemptAt().isAfter(now))
      return;
    var admin = users.findById(e.getAdminUserId()).orElse(null);
    if (admin == null
        || admin.getStatus() != UserStatus.ACTIVE
        || admin.getEmail() == null
        || admin.getEmail().isBlank()
        || roles.findRoleCodesByUserId(admin.getId()).stream()
            .noneMatch("ADMIN"::equalsIgnoreCase)) {
      e.setCancelled(true);
      return;
    }
    e.setAttempts(e.getAttempts() + 1);
    try {
      var m = new SimpleMailMessage();
      m.setFrom(MailBranding.from(from));
      m.setTo(admin.getEmail());
      m.setSubject(e.getSubject());
      m.setText(e.getBody());
      BrandedEmail.sendText(sender, m);
      e.setSentAt(now);
      e.setLastError(null);
    } catch (RuntimeException failure) {
      e.setLastError(failure.getClass().getSimpleName());
      e.setNextAttemptAt(
          now.plusSeconds(Math.min(3600, 30L * (1L << Math.min(7, e.getAttempts() - 1)))));
      org.slf4j.LoggerFactory.getLogger(getClass())
          .warn(
              "Admin notification delivery failed; queued for retry. notificationId={},"
                  + " adminUserId={}, failure={}",
              e.getId(),
              admin.getId(),
              failure.getClass().getSimpleName());
    }
  }
}
