package com.drukconnect.drukconnect.service.moderation;

import com.drukconnect.drukconnect.common.*;
import com.drukconnect.drukconnect.entity.authentication.User;
import com.drukconnect.drukconnect.entity.moderation.VouchAppeal;
import com.drukconnect.drukconnect.enums.authentication.*;
import com.drukconnect.drukconnect.repository.authentication.*;
import com.drukconnect.drukconnect.repository.moderation.VouchAppealRepository;
import com.drukconnect.drukconnect.util.MailBranding;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VouchAppealService {
    @org.springframework.beans.factory.annotation.Autowired private com.drukconnect.drukconnect.service.notification.AdminApprovalNotifications adminNotifications;
  @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager em;

  @org.springframework.beans.factory.annotation.Autowired
  private com.drukconnect.drukconnect.repository.authentication.UserRoleRepository adminRoles;

  private final UserRepository users;
  private final VouchWithdrawalRequestRepository withdrawals;
  private final VouchAppealRepository appeals;
  private final JavaMailSender mail;

  @Value("${app.mail.from}")
  private String from;

  @Value("${app.frontend-url:http://localhost:3000}")
  private String frontend;

  public VouchAppealService(
      UserRepository users,
      VouchWithdrawalRequestRepository withdrawals,
      VouchAppealRepository appeals,
      JavaMailSender mail) {
    this.users = users;
    this.withdrawals = withdrawals;
    this.appeals = appeals;
    this.mail = mail;
  }

  public long count(UUID id) {
    return withdrawals.countByVouchVouchedUserIdAndStatus(id, VouchWithdrawalStatus.APPROVED);
  }

  @Transactional(readOnly = true)
  public void assertCanReceive(UUID id) {
    if (isRequired(id))
      throw new ApiException(
          HttpStatus.FORBIDDEN,
          "VOUCH_APPEAL_REQUIRED",
          "An approved vouch appeal is required after repeated withdrawals. Open your appeal email"
              + " or the vouch recovery page to appeal.");
  }

  @Transactional(readOnly = true)
  public boolean isRequired(UUID id) {
    return appeals.requiresAppeal(id);
  }

  @Transactional
  public void assertCanReceiveLocked(UUID id) {
    users.findForProfileUpdate(id).orElseThrow(this::invalid);
    assertCanReceive(id);
  }

  @Transactional
  public void withdrawalApproved(User lister) {
    long n = count(lister.getId());
    if (n < 2) return;
    VouchAppeal a =
        appeals.findByListerIdAndWithdrawalCount(lister.getId(), n).orElseGet(VouchAppeal::new);
    a.setLister(lister);
    a.setWithdrawalCount(n);
    String token = token();
    a.setTokenHash(hash(token));
    a.setTokenExpiresAt(Instant.now().plusSeconds(30L * 86400));
    appeals.saveAndFlush(a);
    notify(
        lister,
        "Vouch appeal required",
        "There have now been "
            + n
            + " approved vouch withdrawals for your account. Before signing in or requesting or"
            + " receiving more vouches, please submit an appeal. Your email is fixed to your lister"
            + " account.\n\n"
            + frontend.replaceAll("/+$", "")
            + "/vouch-appeal?token="
            + token
            + "\n\n"
            + "This private link expires in 30 days. You can also access your appeal through vouch"
            + " recovery after signing in.");
  }

  public record Form(
      UUID id,
      String email,
      String status,
      long withdrawalCount,
      String appealReason,
      String moderationReason) {}

  private Form form(VouchAppeal a) {
    return new Form(
        a.getId(),
        a.getLister().getEmail(),
        a.getStatus(),
        a.getWithdrawalCount(),
        a.getAppealReason(),
        a.getModerationReason());
  }

  private ApiException invalid() {
    return new ApiException(
        HttpStatus.BAD_REQUEST,
        "INVALID_APPEAL_LINK",
        "This appeal link is invalid or expired. Sign in and open vouch recovery to submit your"
            + " appeal.");
  }

  private VouchAppeal linked(String token) {
    if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) throw invalid();
    var a = appeals.findByTokenHash(hash(token)).orElseThrow(this::invalid);
    if (a.getTokenExpiresAt() == null || !a.getTokenExpiresAt().isAfter(Instant.now()))
      throw invalid();
    return a;
  }

  @Transactional(readOnly = true)
  public Form byToken(String token) {
    return form(linked(token));
  }

  @Transactional
  public Form submitToken(String token, String reason) {
    var first = linked(token);
    users.findForProfileUpdate(first.getLister().getId()).orElseThrow(this::invalid);
    var a = linked(token);
    em.refresh(a);
    return submit(a, reason);
  }

  @Transactional
  public Form mine(UUID id) {
    User u = users.findForProfileUpdate(id).orElseThrow(this::invalid);
    if (u.getAccessType() != AccessTypeEnum.LISTER || u.getStatus() != UserStatus.ACTIVE)
      throw invalid();
    long n = count(id);
    if (n < 2) return new Form(null, u.getEmail(), "NOT_REQUIRED", n, null, null);
    var a =
        appeals
            .findByListerIdAndWithdrawalCount(id, n)
            .orElseGet(
                () -> {
                  var x = new VouchAppeal();
                  x.setLister(u);
                  x.setWithdrawalCount(n);
                  return appeals.saveAndFlush(x);
                });
    return form(a);
  }

  @Transactional
  public Form submitMine(UUID id, String reason) {
    var f = mine(id);
    if (f.id() == null) throw invalid();
    return submit(appeals.findById(f.id()).orElseThrow(this::invalid), reason);
  }

  private Form submit(VouchAppeal a, String reason) {
    if (reason == null || reason.isBlank() || reason.length() > 3000)
      throw new ApiException(
          HttpStatus.BAD_REQUEST,
          "INVALID_REASON",
          "Enter an appeal reason of up to 3000 characters.");
    if (a.getLister().getStatus() != UserStatus.ACTIVE
        || count(a.getLister().getId()) != a.getWithdrawalCount()) throw invalid();
    if (!Set.of("AWAITING_SUBMISSION", "REJECTED").contains(a.getStatus()))
      throw new ApiException(
          HttpStatus.CONFLICT,
          "APPEAL_ALREADY_SUBMITTED",
          "This appeal has already been submitted.");
    a.setAppealReason(reason.trim());
    a.setStatus("PENDING");
    a.setSubmittedAt(Instant.now());
    a.setModeratedAt(null);
    a.setModeratedBy(null);
    a.setModerationReason(null);
    appeals.saveAndFlush(a);
    adminNotifications.enqueue("vouch-appeal:"+a.getId()+":"+a.getSubmittedAt(),"New vouch appeal awaiting approval",
        "Lister: "+a.getLister().getFirstName()+" "+a.getLister().getLastName()+"\nAppeal: "+a.getAppealReason()+"\nReference: "+a.getId(),"/admin/appeals?type=vouch-appeals");
    return form(a);
  }

  @Transactional
  public Form moderate(UUID adminId, UUID id, String action, String reason) {
    User admin = users.findById(adminId).orElseThrow(this::invalid);
    if (adminRoles.findRoleCodesByUserId(adminId).stream().noneMatch("ADMIN"::equalsIgnoreCase)
        || admin.getStatus() != UserStatus.ACTIVE)
      throw new ApiException(HttpStatus.FORBIDDEN, "ADMIN_REQUIRED", "Active admin required");
    var original = appeals.findById(id).orElseThrow(this::invalid);
    users.findForProfileUpdate(original.getLister().getId()).orElseThrow(this::invalid);
    var a = appeals.findById(id).orElseThrow(this::invalid);
    em.refresh(a);
    if (!a.getStatus().equals("PENDING"))
      throw new ApiException(
          HttpStatus.CONFLICT, "APPEAL_NOT_PENDING", "Only pending appeals can be moderated");
    if (!Set.of("APPROVE", "REJECT").contains(action)
        || reason == null
        || reason.isBlank()
        || reason.length() > 1000)
      throw new ApiException(
          HttpStatus.BAD_REQUEST,
          "INVALID_DECISION",
          "Provide a decision and reason (up to 1000 characters)");
    a.setStatus(action.equals("APPROVE") ? "APPROVED" : "REJECTED");
    a.setModerationReason(reason.trim());
    a.setModeratedAt(Instant.now());
    a.setModeratedBy(admin);
    appeals.saveAndFlush(a);
    var history = new com.drukconnect.drukconnect.entity.moderation.VouchAppealDecision();
    history.setAppeal(a);
    history.setAppealReason(a.getAppealReason());
    history.setStatus(a.getStatus());
    history.setReason(a.getModerationReason());
    history.setAdminUserId(adminId);
    em.persist(history);
    notify(
        a.getLister(),
        "Vouch appeal " + a.getStatus().toLowerCase(),
        "Your vouch appeal has been "
            + a.getStatus().toLowerCase()
            + ".\nReason: "
            + a.getModerationReason()
            + "\n\n"
            + (a.getStatus().equals("APPROVED")
                ? "You can request and receive vouches again. Sign in to continue. "
                : "You can revise your appeal through the original link or vouch recovery. ")
            + frontend
            + "/sign-in");
    return form(a);
  }

  private void notify(User u, String subject, String body) {
    try {
      SimpleMailMessage m = new SimpleMailMessage();
      m.setFrom(MailBranding.from(from));
      m.setTo(u.getEmail());
      m.setSubject(subject + " — Bhutanese Marketplace");
      m.setText("Hello " + u.getFirstName() + ",\n\n" + body);
      com.drukconnect.drukconnect.util.BrandedEmail.sendText(mail, m, com.drukconnect.drukconnect.util.EmailAudience.LISTER);
    } catch (Exception e) {
      org.slf4j.LoggerFactory.getLogger(getClass())
          .warn("Vouch appeal notification failed for user {}", u.getId());
    }
  }

  private String token() {
    byte[] b = new byte[32];
    new SecureRandom().nextBytes(b);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
  }

  private String hash(String t) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(t.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
