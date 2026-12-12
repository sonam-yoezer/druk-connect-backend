package com.drukconnect.drukconnect.service.moderation;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.drukconnect.drukconnect.common.ApiException;
import com.drukconnect.drukconnect.dto.authentication.*;
import com.drukconnect.drukconnect.dto.feedback.UpdateFeedbackStatusRequest;
import com.drukconnect.drukconnect.entity.authentication.*;
import com.drukconnect.drukconnect.entity.feedback.*;
import com.drukconnect.drukconnect.entity.moderation.*;
import com.drukconnect.drukconnect.enums.authentication.*;
import com.drukconnect.drukconnect.enums.feedback.*;
import com.drukconnect.drukconnect.enums.moderation.*;
import com.drukconnect.drukconnect.repository.authentication.*;
import com.drukconnect.drukconnect.repository.feedback.PlatformFeedbackRepository;
import com.drukconnect.drukconnect.repository.moderation.*;
import com.drukconnect.drukconnect.service.authentication.*;
import com.drukconnect.drukconnect.service.dashboard.WebsiteVisitService;
import com.drukconnect.drukconnect.service.feedback.PlatformFeedbackService;
import com.drukconnect.drukconnect.util.*;
import jakarta.persistence.EntityManager;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import jakarta.mail.internet.MimeMessage;
import com.drukconnect.drukconnect.util.EmailTestContent;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:admin_workflows;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.jpa.hibernate.ddl-auto=create-drop",
      "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
      "spring.flyway.enabled=false",
      "app.mail.enabled=false",
      "app.sms.enabled=false"
    })
@Transactional
class AdminWorkflowIntegrationTest {
  @Autowired VouchAppealService appeals;
  @Autowired VouchAppealRepository appealRepo;
  @Autowired UserRepository users;
  @Autowired VouchRequestRepository requests;
  @Autowired VouchRepository vouches;
  @Autowired VouchWithdrawalRequestRepository withdrawals;
  @Autowired VouchService decisions;
  @Autowired BuyerOfferedVouchService voluntary;
  @Autowired AdminCaseService cases;
  @Autowired AdminCaseExportService exports;
  @Autowired ListerScamReportRepository reports;
  @Autowired PlatformFeedbackService feedback;
  @Autowired PlatformFeedbackRepository feedbackRepo;
  @Autowired WebsiteVisitService visits;
  @Autowired EntityManager em;
  @MockitoBean UserRoleRepository roles;
  @MockitoBean JavaMailSender mail;
  @MockitoBean AuditService audit;
  @MockitoBean VouchWithdrawalEmailSender withdrawalEmails;
  @MockitoBean PlatformFeedbackNotificationSender feedbackEmails;
  @MockitoBean com.drukconnect.drukconnect.service.notification.AdminApprovalNotifications notifications;
  @Autowired ListerScamModerationService scamModeration;
  @Autowired ListerPostingRestrictionRepository restrictions;
  @MockitoBean ListingModerationLookup listingLookup;
  User admin, lister, buyer;

  @BeforeEach
  void setup() {
    when(mail.createMimeMessage()).thenAnswer(i -> new MimeMessage(jakarta.mail.Session.getInstance(new Properties())));
    admin = user(AccessTypeEnum.BUYER);
    lister = user(AccessTypeEnum.LISTER);
    buyer = user(AccessTypeEnum.BUYER);
    when(roles.findRoleCodesByUserId(admin.getId())).thenReturn(List.of("ADMIN"));
  }

  User user(AccessTypeEnum access) {
    var u = new User();
    u.setFirstName("Workflow");
    u.setLastName("Member");
    u.setEmail(UUID.randomUUID() + "@example.com");
    u.setPhoneNumber(UUID.randomUUID().toString().substring(0, 18));
    u.setAccessType(access);
    u.setStatus(UserStatus.ACTIVE);
    u.setPasswordHash("test-only");
    return users.saveAndFlush(u);
  }

  Vouch vouch(User provider) {
    var req = new VouchRequestEntity();
    req.setRequester(lister);
    req.setTarget(provider);
    req.setMessage("Vouch request");
    req.setStatus(VouchRequestStatus.ACCEPTED);
    requests.saveAndFlush(req);
    var v = new Vouch();
    v.setVoucherUser(provider);
    v.setVouchedUser(lister);
    v.setRequest(req);
    v.setStatus(VouchStatus.ACTIVE);
    return vouches.saveAndFlush(v);
  }

  VouchWithdrawalRequest withdrawn() {
    var v = vouch(user(AccessTypeEnum.BUYER));
    v.setStatus(VouchStatus.WITHDRAWN);
    var w = new VouchWithdrawalRequest();
    w.setVouch(v);
    w.setRequestedBy(v.getVoucherUser());
    w.setReason("Service concerns");
    w.setStatus(VouchWithdrawalStatus.APPROVED);
    w.setModeratedBy(admin);
    w.setModeratedAt(Instant.now());
    return withdrawals.saveAndFlush(w);
  }

  String issue() {
    appeals.withdrawalApproved(lister);
    var capture = ArgumentCaptor.forClass(MimeMessage.class);
    verify(mail, atLeastOnce()).send(capture.capture());
    String body =
        capture.getAllValues().stream()
            .map(EmailTestContent::plain)
            .filter(s -> s != null && s.contains("?token="))
            .reduce((a, b) -> b)
            .orElseThrow();
    return body.split("\\?token=")[1].split("\\s")[0];
  }

  @Test
  void firstWithdrawalAllowsRecoverySecondRequiresEmailBoundAppealThenApprovalUnlocks() {
    withdrawn();
    assertDoesNotThrow(() -> appeals.assertCanReceive(lister.getId()));
    withdrawn();
    String token = issue();
    var form = appeals.byToken(token);
    assertEquals(lister.getEmail(), form.email());
    assertEquals("AWAITING_SUBMISSION", form.status());
    assertEquals(2, form.withdrawalCount());
    assertEquals(
        "VOUCH_APPEAL_REQUIRED",
        assertThrows(ApiException.class, () -> appeals.assertCanReceive(lister.getId())).getCode());
    appeals.submitToken(token, "I have addressed the service issues.");
    verify(notifications).enqueue(startsWith("vouch-appeal:"), contains("appeal"), contains("I have addressed"), eq("/admin/appeals?type=vouch-appeals"));
    assertEquals("PENDING", appeals.byToken(token).status());
    assertThrows(ApiException.class, () -> appeals.submitToken(token, "Duplicate"));
    appeals.moderate(
        admin.getId(), form.id(), "APPROVE", "Evidence confirms the issues are resolved");
    assertDoesNotThrow(() -> appeals.assertCanReceive(lister.getId()));
    withdrawn();
    assertThrows(ApiException.class, () -> appeals.assertCanReceive(lister.getId()));
    assertEquals("AWAITING_SUBMISSION", appeals.mine(lister.getId()).status());
  }

  @Test
  void existingInvitationsAndVoluntaryVouchesCannotBypassAppeal() {
    withdrawn();
    withdrawn();
    var req = new VouchRequestEntity();
    req.setRequester(lister);
    req.setTarget(buyer);
    req.setMessage("Earlier pending request");
    req.setStatus(VouchRequestStatus.PENDING);
    requests.saveAndFlush(req);
    assertEquals(
        "VOUCH_APPEAL_REQUIRED",
        assertThrows(
                ApiException.class,
                () ->
                    decisions.respond(
                        buyer.getId(), req.getId(), new RespondVouchRequest(true), null))
            .getCode());
    assertEquals(
        "VOUCH_APPEAL_REQUIRED",
        assertThrows(ApiException.class, () -> voluntary.give(buyer.getId(), lister.getId(), null))
            .getCode());
    assertEquals(0, vouches.countActiveVouchesByUserId(lister.getId()));
  }

  @Test
  void tamperedExpiredAndOtherAccountsCannotSubmitLinkedAppeal() {
    withdrawn();
    withdrawn();
    String token = issue();
    assertThrows(ApiException.class, () -> appeals.byToken("wrong"));
    var form = appeals.byToken(token);
    var stored = appealRepo.findById(form.id()).orElseThrow();
    stored.setTokenExpiresAt(Instant.now().minusSeconds(1));
    appealRepo.saveAndFlush(stored);
    assertThrows(ApiException.class, () -> appeals.submitToken(token, "Changed"));
    assertEquals("NOT_REQUIRED", appeals.mine(user(AccessTypeEnum.LISTER).getId()).status());
    assertThrows(ApiException.class, () -> appeals.mine(buyer.getId()));
  }

  @Test
  void rejectedResubmissionPreservesEarlierDecisionHistory() {
    withdrawn();
    withdrawn();
    String token = issue();
    var f = appeals.submitToken(token, "First explanation");
    appeals.moderate(admin.getId(), f.id(), "REJECT", "More evidence needed");
    appeals.submitToken(token, "Further evidence supplied");
    appeals.moderate(admin.getId(), f.id(), "APPROVE", "Evidence accepted");
    var history = cases.vouchHistory(admin.getId(), f.id());
    assertEquals(2, history.size());
    assertEquals("First explanation", history.get(1).get("appealReason"));
    assertEquals("REJECTED", history.get(1).get("status"));
  }

  ListerScamReport report(String reason, Instant time, ScamReportStatus status) {
    var r = new ListerScamReport();
    r.setReporter(buyer);
    r.setReportedLister(lister);
    r.setSourceListingId(UUID.randomUUID());
    r.setSourceListingTitle("Historical service");
    r.setReason(reason);
    r.setReportedAt(time);
    r.setStatus(status);
    return reports.saveAndFlush(r);
  }

  @Test
  void historicalRowsStatusAndInclusiveDateFiltersAreRetained() {
    report("Older", Instant.parse("2026-11-02T00:00:00Z"), ScamReportStatus.APPROVED);
    report("Later", Instant.parse("2026-11-03T00:00:00Z"), ScamReportStatus.REJECTED);
    var p =
        cases.list(
            admin.getId(),
            "scam-reports",
            "ALL",
            LocalDate.parse("2026-11-02"),
            LocalDate.parse("2026-11-02"),
            1,
            20);
    assertEquals(1, p.total());
    assertEquals("APPROVED", p.rows().getFirst().status());
    assertEquals(1, p.totals().get("APPROVED"));
    assertThrows(
        ApiException.class,
        () -> cases.list(buyer.getId(), "scam-reports", "ALL", null, null, 1, 20));
    assertThrows(
        ApiException.class,
        () -> cases.list(admin.getId(), "scam-reports", "BOGUS", null, null, 1, 20));
  }

  @Test
  void exportsIncludeAllFilteredRowsAndNeutralizeCsvFormulas() throws Exception {
    report("=HYPERLINK(\"https://example.com\")", Instant.now(), ScamReportStatus.APPROVED);
    report("Retained rejection", Instant.now(), ScamReportStatus.REJECTED);
    String csv =
        new String(
            exports.export(admin.getId(), "scam-reports", "ALL", null, null, "csv"),
            StandardCharsets.UTF_8);
    assertTrue(csv.contains("'=HYPERLINK"));
    assertTrue(csv.contains("Retained rejection"));
    try (var wb =
        new XSSFWorkbook(
            new ByteArrayInputStream(
                exports.export(admin.getId(), "scam-reports", "APPROVED", null, null, "xlsx")))) {
      assertEquals(1, wb.getSheetAt(0).getLastRowNum());
      assertEquals("APPROVED", wb.getSheetAt(0).getRow(1).getCell(1).getStringCellValue());
    }
  }

  @Test
  void excelEmbedsAvailableFeedbackScreenshot() throws Exception {
    Path file = Files.createTempFile("feedback-export-", ".png");
    try {
      ImageIO.write(new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB), "png", file.toFile());
      var f = feedback();
      f.setScreenshotPath(file.toString());
      feedbackRepo.saveAndFlush(f);
      try (var wb =
          new XSSFWorkbook(
              new ByteArrayInputStream(
                  exports.export(admin.getId(), "feedback", "ALL", null, null, "xlsx")))) {
        assertEquals(1, wb.getAllPictures().size());
      }
    } finally {
      Files.deleteIfExists(file);
    }
  }

  PlatformFeedback feedback() {
    var f = new PlatformFeedback();
    f.setSource(FeedbackSource.FORM);
    f.setFeedbackType(FeedbackType.SUGGESTION);
    f.setPerspective(FeedbackPerspective.BROWSING_USER);
    f.setSubmittedBy(buyer);
    f.setSubmitterEmailSnapshot(buyer.getEmail());
    f.setSubmitterNameSnapshot("Buyer");
    f.setMessage("Please improve search");
    return feedbackRepo.saveAndFlush(f);
  }

  @Test
  void feedbackReasonIsPersistedPassedToEmailAndHistoryRetained() {
    var f = feedback();
    feedback.updateStatus(
        admin.getId(),
        f.getId(),
        new UpdateFeedbackStatusRequest(FeedbackStatus.IN_PROGRESS, "Investigating this request"),
        null);
    var sent = ArgumentCaptor.forClass(PlatformFeedback.class);
    verify(feedbackEmails).sendStatusUpdatedToUser(eq(buyer), sent.capture());
    assertEquals("Investigating this request", sent.getValue().getStatusReason());
    feedback.updateStatus(
        admin.getId(),
        f.getId(),
        new UpdateFeedbackStatusRequest(FeedbackStatus.RESOLVED, "The fix is now available"),
        null);
    assertEquals(2, cases.feedbackHistory(admin.getId(), f.getId()).size());
    assertEquals(
        "The fix is now available",
        feedbackRepo.findById(f.getId()).orElseThrow().getStatusReason());
  }

  @Test
  void websiteVisitsAreIdempotentAndMissingDaysAreZeroFilled() {
    UUID id = UUID.randomUUID();
    long before = visits.analytics(admin.getId(), 7).periodTotal();
    visits.visit(id);
    visits.visit(id);
    visits.visit(UUID.randomUUID());
    var a = visits.analytics(admin.getId(), 7);
    assertEquals(before + 2, a.periodTotal());
    assertEquals(7, a.days().size());
    assertEquals(a.total(), a.days().getLast().cumulative());
    assertThrows(ApiException.class, () -> visits.analytics(buyer.getId(), 30));
  }

  @Autowired org.springframework.web.context.WebApplicationContext context;

  @Test
  void approvedWithdrawalEndpointTriggersGateExactlyAtSecondApproval() {
    var first = new VouchWithdrawalRequest();
    first.setVouch(vouch(user(AccessTypeEnum.BUYER)));
    first.setRequestedBy(first.getVouch().getVoucherUser());
    first.setReason("Withdrawal one");
    withdrawals.saveAndFlush(first);
    decisions.moderateWithdrawal(
        admin.getId(),
        first.getId(),
        new ModerateVouchWithdrawalRequest(VouchWithdrawalAction.APPROVE, "Approved one"),
        null);
    assertDoesNotThrow(() -> appeals.assertCanReceive(lister.getId()));
    var second = new VouchWithdrawalRequest();
    second.setVouch(vouch(user(AccessTypeEnum.BUYER)));
    second.setRequestedBy(second.getVouch().getVoucherUser());
    second.setReason("Withdrawal two");
    withdrawals.saveAndFlush(second);
    decisions.moderateWithdrawal(
        admin.getId(),
        second.getId(),
        new ModerateVouchWithdrawalRequest(VouchWithdrawalAction.APPROVE, "Approved two"),
        null);
    assertThrows(ApiException.class, () -> appeals.assertCanReceive(lister.getId()));
    assertEquals(
        2, cases.list(admin.getId(), "withdrawals", "APPROVED", null, null, 1, 20).total());
    verify(mail).send(any(MimeMessage.class));
  }

  @Test
  void publicLinkAndAdminPermissionsWorkAndInternalImagePathsStayPrivate() throws Exception {
    var mvc =
        org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(context)
            .apply(
                org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers
                    .springSecurity())
            .build();
    withdrawn();
    withdrawn();
    String token = issue();
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/public/vouch-appeal")
                .param("token", token))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.email")
                .value(lister.getEmail()));
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                "/api/v1/admin/cases/withdrawals"))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                .isUnauthorized());
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/admin/cases/withdrawals")
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.jwt()
                        .jwt(j -> j.subject(admin.getId().toString()))
                        .authorities(
                            new org.springframework.security.core.authority.SimpleGrantedAuthority(
                                "ROLE_ADMIN"))))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                    "$.rows[0].photoPath")
                .doesNotExist());
  }

  @Test
  void actualFeedbackEmailContainsEscapedDecisionReason() throws Exception {
    var message =
        new jakarta.mail.internet.MimeMessage(jakarta.mail.Session.getInstance(new Properties()));
    when(mail.createMimeMessage()).thenReturn(message);
    var sender = new PlatformFeedbackEmailNotificationSender(mail, roles, "team@example.com");
    var f = feedback();
    f.setStatusReason("Fixed <script>please check</script>");
    sender.sendStatusUpdatedToUser(buyer, f);
    message.saveChanges();
    String body = EmailTestContent.html(message);
    assertTrue(body.contains("Reason:"));
    assertTrue(body.contains("&lt;script&gt;"));
    assertFalse(body.contains("<script>"));
  }

  @Autowired AuthService auth;
  @Autowired VouchRecoveryService recovery;
  @Autowired org.springframework.security.crypto.password.PasswordEncoder passwords;
  @Autowired com.drukconnect.drukconnect.security.AccessTokenValidator tokenValidator;
  private static final com.drukconnect.drukconnect.common.RequestMetadata LOGIN_META =
      new com.drukconnect.drukconnect.common.RequestMetadata("127.0.0.1", "Appeal regression test");

  private void prepareLogin() {
    lister.setPasswordHash(passwords.encode("SecurePassword123!"));
    lister.setEmailVerifiedAt(Instant.now());
    users.saveAndFlush(lister);
  }

  @Test
  void threeRemainingVouchesDoNotAllowLoginUntilAppealApproval() {
    prepareLogin();
    for (int i = 0; i < 3; i++) vouch(user(AccessTypeEnum.BUYER));
    withdrawn();
    withdrawn();
    var blocked = auth.login(new LoginRequest(lister.getEmail(), "SecurePassword123!"), LOGIN_META);
    assertEquals(LoginStatus.VOUCH_REQUIRED, blocked.loginStatus());
    assertNull(blocked.tokens());
    assertNotNull(blocked.vouchRecoveryToken());
    assertEquals(3, blocked.activeVouchCount());
    assertEquals(0, blocked.vouchesNeeded());
    assertTrue(blocked.message().contains("appeal"));
    var progress = recovery.getVouchCount(lister.getId());
    assertFalse(progress.requirementMet());
    assertTrue(progress.appealRequired());
    assertDoesNotThrow(() -> recovery.getRequestCount(lister.getId()));
    var form = appeals.submitMine(lister.getId(), "Issues addressed, please restore access");
    assertEquals(
        LoginStatus.VOUCH_REQUIRED,
        auth.login(new LoginRequest(lister.getEmail(), "SecurePassword123!"), LOGIN_META)
            .loginStatus());
    appeals.moderate(admin.getId(), form.id(), "APPROVE", "Account reviewed and approved");
    assertTrue(recovery.getVouchCount(lister.getId()).requirementMet());
    assertFalse(recovery.getVouchCount(lister.getId()).appealRequired());
    assertEquals(
        LoginStatus.AUTHENTICATED,
        auth.login(new LoginRequest(lister.getEmail(), "SecurePassword123!"), LOGIN_META)
            .loginStatus());
  }

  @Test
  void existingAccessAndRefreshTokensCannotBypassRequiredAppeal() {
    prepareLogin();
    for (int i = 0; i < 3; i++) vouch(user(AccessTypeEnum.BUYER));
    var login = auth.login(new LoginRequest(lister.getEmail(), "SecurePassword123!"), LOGIN_META);
    var session =
        em.createQuery("select s from AuthSession s where s.user.id=:id", AuthSession.class)
            .setParameter("id", lister.getId())
            .getSingleResult();
    var jwt =
        org.springframework.security.oauth2.jwt.Jwt.withTokenValue("test")
            .header("alg", "none")
            .subject(lister.getId().toString())
            .claim("jti", session.getCurrentAccessJti())
            .claim("type", "access")
            .claim("sid", session.getId().toString())
            .build();
    assertFalse(tokenValidator.validate(jwt).hasErrors());
    withdrawn();
    withdrawn();
    assertTrue(tokenValidator.validate(jwt).hasErrors());
    assertEquals(
        "VOUCH_APPEAL_REQUIRED",
        assertThrows(
                ApiException.class,
                () ->
                    auth.refresh(
                        new RefreshTokenRequest(login.tokens().refreshToken()), LOGIN_META))
            .getCode());
    assertEquals("VOUCH_APPEAL_REQUIRED", session.getRevocationReason());
  }

  @Test
  void rejectionAndLaterWithdrawalKeepLoginRestricted() {
    prepareLogin();
    for (int i = 0; i < 3; i++) vouch(user(AccessTypeEnum.BUYER));
    withdrawn();
    withdrawn();
    var f = appeals.submitMine(lister.getId(), "Please review");
    appeals.moderate(admin.getId(), f.id(), "REJECT", "More evidence required");
    assertEquals(
        LoginStatus.VOUCH_REQUIRED,
        auth.login(new LoginRequest(lister.getEmail(), "SecurePassword123!"), LOGIN_META)
            .loginStatus());
    appeals.submitMine(lister.getId(), "Evidence supplied");
    appeals.moderate(admin.getId(), f.id(), "APPROVE", "Approved");
    withdrawn();
    assertEquals(
        LoginStatus.VOUCH_REQUIRED,
        auth.login(new LoginRequest(lister.getEmail(), "SecurePassword123!"), LOGIN_META)
            .loginStatus());
  }

  @Test void emailAssetsAndCopyPageArePublicAndDoNotExposeCodesInServerHtml() throws Exception {
    var mvc=org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(context).apply(org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity()).build();
    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/email/assets/logo.png"))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().contentType("image/png"));
    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/email/copy-code"))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control","no-store"))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Referrer-Policy","no-referrer"))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(org.hamcrest.Matchers.containsString("Copy your verification code")));
    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/email/copy-code.js"))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/email/copy-code.css"))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
  }
  @Test void scamReportAndAppealQueueAdminEmails() {
    var listingId=UUID.randomUUID();
    when(listingLookup.requireListing(listingId)).thenReturn(new ListingModerationLookup.ListingTarget(listingId,lister.getId(),"Community service"));
    var report=scamModeration.reportLister(buyer.getId(),listingId,new com.drukconnect.drukconnect.dto.moderation.CreateListerScamReportRequest("Service concern","Please investigate"),null);
    verify(notifications).enqueue(eq("scam-report:"+report.reportId()),contains("scam report"),contains("Please investigate"),eq("/admin/reports"));
    var restriction=new ListerPostingRestriction();restriction.setLister(lister);restriction.setSourceReport(reports.findById(report.reportId()).orElseThrow());restriction.setReason("Approved report");restrictions.saveAndFlush(restriction);
    scamModeration.submitAppeal(lister.getId(),new com.drukconnect.drukconnect.dto.moderation.CreateListerScamAppealRequest("Evidence addressing report"),null);
    verify(notifications).enqueue(startsWith("scam-appeal:"),contains("scam appeal"),contains("Evidence addressing report"),eq("/admin/appeals?type=scam-appeals"));
  }
  @Test void feedbackAndWithdrawalQueueAdminEmails() {
    var f=feedback.submitFeedback(buyer.getId(),new com.drukconnect.drukconnect.dto.feedback.CreatePlatformFeedbackRequest(FeedbackType.SUGGESTION,FeedbackPerspective.BROWSING_USER,"Please improve search",false),null,null);
    verify(notifications).enqueue(eq("feedback:"+f.feedbackId()),contains("feedback"),contains("Please improve search"),eq("/admin/feedback"));
    var v=vouch(buyer);
    decisions.requestVouchWithdrawal(buyer.getId(),v.getId(),new RequestVouchWithdrawalRequest("Service concern"),null);
    verify(notifications).enqueue(startsWith("withdrawal:"),contains("withdrawal"),contains("Service concern"),eq("/admin/withdrawals"));
  }

}
