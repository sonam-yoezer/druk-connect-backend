package com.drukconnect.drukconnect.service.notification;

import com.drukconnect.drukconnect.entity.notification.AdminApprovalEmail;
import com.drukconnect.drukconnect.enums.authentication.UserStatus;
import com.drukconnect.drukconnect.repository.authentication.UserRoleRepository;
import com.drukconnect.drukconnect.repository.notification.AdminApprovalEmailRepository;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminApprovalNotifications {
  private final UserRoleRepository roles;
  private final AdminApprovalEmailRepository emails;

  @Value("${app.mail.enabled:false}")
  private boolean enabled;

  @Value("${app.frontend-url:${FRONTEND_URL:http://localhost:3000}}")
  private String frontend;

  public AdminApprovalNotifications(UserRoleRepository roles, AdminApprovalEmailRepository emails) {
    this.roles = roles;
    this.emails = emails;
  }

  @Transactional
  public void enqueue(String key, String subject, String detail, String path) {
    if (!enabled) return;
    var admins = roles.findUsersByRoleCodeAndStatus("ADMIN", UserStatus.ACTIVE);
    Set<String> recipients = new HashSet<>();
    for (var admin : admins) {
      String address = admin.getEmail();
      if (address == null
          || address.isBlank()
          || !recipients.add(address.trim().toLowerCase(Locale.ROOT))) continue;
      if (emails.existsByEventKeyAndAdminUserId(key, admin.getId())) continue;
      var e = new AdminApprovalEmail();
      e.setEventKey(key);
      e.setAdminUserId(admin.getId());
      e.setSubject(subject + " — Bhutanese Marketplace");
      e.setBody(
          "Hello "
              + admin.getFirstName()
              + ",\n\nA new submission needs your attention.\n\n"
              + detail
              + "\n\nReview it in your admin dashboard:\n\n"
              + frontend.replaceAll("/+$", "")
              + path
              + "\n\n"
              + "Sign in with your administrator account to review the submission. This email does"
              + " not approve or reject it automatically.");
      emails.save(e);
    }
    if (admins.isEmpty())
      org.slf4j.LoggerFactory.getLogger(getClass())
          .warn("Admin approval email not queued: no active ADMIN accounts for event {}", key);
  }
}
