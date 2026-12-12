package com.drukconnect.drukconnect.service.notification;

import com.drukconnect.drukconnect.repository.notification.AdminApprovalEmailRepository;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
public class AdminApprovalEmailDispatcher {
  private final AdminApprovalEmailRepository emails;
  private final AdminApprovalEmailAttempt attempt;

  @Value("${app.mail.enabled:false}")
  private boolean enabled;

  public AdminApprovalEmailDispatcher(
      AdminApprovalEmailRepository emails, AdminApprovalEmailAttempt attempt) {
    this.emails = emails;
    this.attempt = attempt;
  }

  @Scheduled(
      fixedDelayString = "${app.mail.admin-notification-poll-ms:15000}",
      initialDelayString = "${app.mail.admin-notification-initial-delay-ms:15000}")
  public void deliverPending() {
    if (!enabled) return;
    for (var id : emails.due(Instant.now(), PageRequest.of(0, 20))) {
      try {
        attempt.deliver(id);
      } catch (RuntimeException failure) {
        org.slf4j.LoggerFactory.getLogger(getClass())
            .warn("Admin notification will be retried. notificationId={}", id);
      }
    }
  }
}
