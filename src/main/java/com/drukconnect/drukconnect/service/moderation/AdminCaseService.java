package com.drukconnect.drukconnect.service.moderation;

import com.drukconnect.drukconnect.common.ApiException;
import com.drukconnect.drukconnect.entity.authentication.*;
import com.drukconnect.drukconnect.entity.feedback.*;
import com.drukconnect.drukconnect.entity.listing.*;
import com.drukconnect.drukconnect.entity.moderation.*;
import com.drukconnect.drukconnect.enums.authentication.UserStatus;
import com.drukconnect.drukconnect.repository.authentication.*;
import jakarta.persistence.*;
import jakarta.persistence.criteria.*;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminCaseService {
  @PersistenceContext private EntityManager em;
  private final UserRepository users;
  private final UserRoleRepository roles;

  public AdminCaseService(UserRepository users, UserRoleRepository roles) {
    this.users = users;
    this.roles = roles;
  }

  public void requireAdmin(UUID id) {
    var u = users.findById(id).orElseThrow(() -> error("Admin required"));
    if (u.getStatus() != UserStatus.ACTIVE
        || roles.findRoleCodesByUserId(id).stream().noneMatch("ADMIN"::equalsIgnoreCase))
      throw new ApiException(HttpStatus.FORBIDDEN, "ADMIN_REQUIRED", "Active admin required");
  }

  public record CaseRow(
      UUID id,
      String kind,
      String status,
      Instant submittedAt,
      Instant moderatedAt,
      String person,
      String email,
      UUID personId,
      String lister,
      UUID listerId,
      String reason,
      String details,
      String decisionReason,
      String moderator,
      UUID listingId,
      String listingTitle,
      UUID sourceReportId,
      String photoUrl,
      @com.fasterxml.jackson.annotation.JsonIgnore String photoPath,
      @com.fasterxml.jackson.annotation.JsonIgnore String photoKind) {}

  public record Page(
      List<CaseRow> rows,
      long total,
      int page,
      int size,
      int totalPages,
      Map<String, Long> totals) {}

  private record Type(Class<?> entity, String date, Set<String> statuses) {}

  private Type type(String kind) {
    return switch (kind) {
      case "withdrawals" ->
          new Type(
              VouchWithdrawalRequest.class,
              "requestedAt",
              Set.of("PENDING", "APPROVED", "REJECTED"));
      case "scam-reports" ->
          new Type(ListerScamReport.class, "reportedAt", Set.of("PENDING", "APPROVED", "REJECTED"));
      case "scam-appeals" ->
          new Type(
              ListerScamAppeal.class, "submittedAt", Set.of("PENDING", "APPROVED", "REJECTED"));
      case "vouch-appeals" ->
          new Type(
              VouchAppeal.class,
              "createdAt",
              Set.of("AWAITING_SUBMISSION", "PENDING", "APPROVED", "REJECTED"));
      case "feedback" ->
          new Type(PlatformFeedback.class, "submittedAt", Set.of("NEW", "IN_PROGRESS", "RESOLVED"));
      default -> throw error("Unknown case type");
    };
  }

  private ApiException error(String text) {
    return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FILTER", text);
  }

  private Predicate[] filters(
      CriteriaBuilder cb, Root<?> r, Type t, String status, LocalDate from, LocalDate to) {
    var p = new ArrayList<Predicate>();
    if (status != null && !status.equals("ALL")) {
      if (!t.statuses.contains(status)) throw error("Invalid status");
      if (t.entity == VouchAppeal.class) p.add(cb.equal(r.get("status"), status));
      else {
        Class enumType = r.get("status").getJavaType();
        p.add(cb.equal(r.get("status"), Enum.valueOf(enumType, status)));
      }
    }
    if (from != null)
      p.add(
          cb.greaterThanOrEqualTo(
              r.<Instant>get(t.date), from.atStartOfDay(ZoneOffset.UTC).toInstant()));
    if (to != null)
      p.add(
          cb.lessThan(
              r.<Instant>get(t.date), to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()));
    return p.toArray(Predicate[]::new);
  }

  @Transactional(readOnly = true)
  public Page list(
      UUID admin, String kind, String status, LocalDate from, LocalDate to, int page, int size) {
    requireAdmin(admin);
    Type t = type(kind);
    if (from != null && to != null && from.isAfter(to))
      throw error("Start date must be before end date");
    if (page < 1 || size < 1 || size > 10000) throw error("Invalid pagination");
    var cb = em.getCriteriaBuilder();
    var q = cb.createQuery(Object.class);
    var r = q.from(t.entity);
    q.select(r)
        .where(filters(cb, r, t, status, from, to))
        .orderBy(cb.desc(r.get(t.date)), cb.desc(r.get("id")));
    var records =
        em.createQuery(q).setFirstResult((page - 1) * size).setMaxResults(size).getResultList();
    var countQ = cb.createQuery(Long.class);
    var cr = countQ.from(t.entity);
    countQ.select(cb.count(cr)).where(filters(cb, cr, t, status, from, to));
    long count = em.createQuery(countQ).getSingleResult();
    var totals = new LinkedHashMap<String, Long>();
    for (String s : new TreeSet<>(t.statuses)) {
      var cq = cb.createQuery(Long.class);
      var x = cq.from(t.entity);
      cq.select(cb.count(x)).where(filters(cb, x, t, s, from, to));
      totals.put(s, em.createQuery(cq).getSingleResult());
    }
    List<CaseRow> rows = new ArrayList<>();
    for (Object o : records) rows.add(row(kind, o));
    return new Page(rows, count, page, size, (int) ((count + size - 1) / size), totals);
  }

  private String name(User u) {
    return u == null ? null : (u.getFirstName() + " " + u.getLastName()).trim();
  }

  private CaseRow row(String kind, Object o) {
    UUID id, personId = null, listerId = null, listingId = null, reportId = null;
    String status,
        person = null,
        email = null,
        lister = null,
        reason = null,
        details = null,
        decision = null,
        moderator = null,
        title = null,
        photoUrl = null,
        photoPath = null,
        photoKind = null;
    Instant submitted, moderated = null;
    User photo = null;
    if (o instanceof VouchWithdrawalRequest w) {
      id = w.getId();
      status = w.getStatus().name();
      submitted = w.getRequestedAt();
      moderated = w.getModeratedAt();
      person = name(w.getRequestedBy());
      email = w.getRequestedBy().getEmail();
      personId = w.getRequestedBy().getId();
      photo = w.getRequestedBy();
      lister = name(w.getVouch().getVouchedUser());
      listerId = w.getVouch().getVouchedUser().getId();
      reason = w.getReason();
      decision = w.getAdminReason();
      moderator = name(w.getModeratedBy());
      details = "Vouched: " + w.getVouch().getVouchedAt();
    } else if (o instanceof ListerScamReport w) {
      id = w.getId();
      status = w.getStatus().name();
      submitted = w.getReportedAt();
      moderated = w.getModeratedAt();
      photo = w.getReporter();
      person = name(photo);
      email = photo.getEmail();
      personId = photo.getId();
      lister = name(w.getReportedLister());
      listerId = w.getReportedLister().getId();
      reason = w.getReason();
      details = w.getDetails();
      decision = w.getModerationReason();
      moderator = name(w.getModeratedBy());
      listingId = w.getSourceListingId();
      title = w.getSourceListingTitle();
    } else if (o instanceof ListerScamAppeal w) {
      id = w.getId();
      status = w.getStatus().name();
      submitted = w.getSubmittedAt();
      moderated = w.getModeratedAt();
      photo = w.getLister();
      person = name(photo);
      email = photo.getEmail();
      personId = photo.getId();
      lister = person;
      listerId = personId;
      reason = w.getAppealReason();
      decision = w.getModerationReason();
      moderator = name(w.getModeratedBy());
      reportId = w.getSourceReport().getId();
      listingId = w.getSourceReport().getSourceListingId();
      title = w.getSourceReport().getSourceListingTitle();
      details =
          "Original report: "
              + w.getSourceReport().getReason()
              + "\n"
              + Objects.toString(w.getSourceReport().getDetails(), "");
    } else if (o instanceof VouchAppeal w) {
      id = w.getId();
      status = w.getStatus();
      submitted = w.getCreatedAt();
      moderated = w.getModeratedAt();
      photo = w.getLister();
      person = name(photo);
      email = photo.getEmail();
      personId = photo.getId();
      lister = person;
      listerId = personId;
      reason = w.getAppealReason();
      decision = w.getModerationReason();
      moderator = name(w.getModeratedBy());
      details =
          "Approved withdrawals at time of appeal: "
              + w.getWithdrawalCount()
              + "\nSubmitted: "
              + Objects.toString(w.getSubmittedAt(), "Not submitted yet");
    } else {
      PlatformFeedback w = (PlatformFeedback) o;
      id = w.getId();
      status = w.getStatus().name();
      submitted = w.getSubmittedAt();
      moderated = w.getStatusUpdatedBy() == null ? null : w.getUpdatedAt();
      person = w.isAnonymous() ? "Anonymous" : w.getSubmitterNameSnapshot();
      email = w.isAnonymous() ? null : w.getSubmitterEmailSnapshot();
      personId = w.isAnonymous() || w.getSubmittedBy() == null ? null : w.getSubmittedBy().getId();
      reason = w.getMessage();
      details =
          w.getFeedbackType()
              + " · "
              + w.getSource()
              + " · "
              + w.getPerspective()
              + " · "
              + Objects.toString(w.getThemeLabel(), "No theme");
      decision = w.getStatusReason();
      moderator = name(w.getStatusUpdatedBy());
      if (w.getScreenshotPath() != null) {
        photoPath = w.getScreenshotPath();
        photoKind = "feedback";
        photoUrl = "/api/v1/admin/feedback/" + id + "/image";
      }
    }
    if (photo != null) {
      photoUrl = photo.getProfileImageUrl();
      photoPath = photo.getProfileImagePath();
      photoKind = "profile";
    }
    if (photoPath == null && listingId != null) {
      var images =
          em.createQuery(
                  "select i from ListingImage i where i.listing.id=:id order by i.sortOrder",
                  ListingImage.class)
              .setParameter("id", listingId)
              .setMaxResults(1)
              .getResultList();
      if (!images.isEmpty()) {
        var image = images.getFirst();
        photoPath = image.getImagePath();
        photoUrl = "/api/v1/listings/images/" + image.getId();
        photoKind = "listing";
      }
    }
    return new CaseRow(
        id, kind, status, submitted, moderated, person, email, personId, lister, listerId, reason,
        details, decision, moderator, listingId, title, reportId, photoUrl, photoPath, photoKind);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> feedbackHistory(UUID admin, UUID id) {
    requireAdmin(admin);
    return em
        .createQuery(
            "select h from FeedbackStatusHistory h where h.feedback.id=:id order by h.changedAt"
                + " desc",
            FeedbackStatusHistory.class)
        .setParameter("id", id)
        .getResultList()
        .stream()
        .map(
            h -> {
              Map<String, Object> m = new LinkedHashMap<>();
              m.put("previousStatus", h.getPreviousStatus());
              m.put("status", h.getStatus());
              m.put("reason", h.getReason());
              m.put("changedAt", h.getChangedAt());
              m.put("admin", users.findById(h.getAdminUserId()).map(this::name).orElse("Admin"));
              return m;
            })
        .toList();
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> vouchHistory(UUID admin, UUID id) {
    requireAdmin(admin);
    return em
        .createQuery(
            "select h from VouchAppealDecision h where h.appeal.id=:id order by h.changedAt desc",
            VouchAppealDecision.class)
        .setParameter("id", id)
        .getResultList()
        .stream()
        .map(
            h -> {
              Map<String, Object> m = new LinkedHashMap<>();
              m.put("status", h.getStatus());
              m.put("appealReason", h.getAppealReason());
              m.put("reason", h.getReason());
              m.put("changedAt", h.getChangedAt());
              m.put("admin", users.findById(h.getAdminUserId()).map(this::name).orElse("Admin"));
              return m;
            })
        .toList();
  }

  @Transactional(readOnly = true)
  public Map<String, Object> listing(UUID admin, UUID id) {
    requireAdmin(admin);
    Listing l = em.find(Listing.class, id);
    if (l == null)
      throw new ApiException(
          HttpStatus.NOT_FOUND,
          "LISTING_NOT_FOUND",
          "This service has been removed. The original title remains in the report.");
    var m = new LinkedHashMap<String, Object>();
    m.put("id", l.getId());
    m.put("title", l.getListingTitle());
    m.put("description", l.getDescription());
    m.put("category", l.getListingCategory());
    m.put("serviceType", l.getServiceType());
    m.put("status", l.getStatus());
    m.put("lister", name(l.getLister()));
    m.put(
        "location",
        String.join(
            ", ",
            Objects.toString(l.getSuburb(), ""),
            Objects.toString(l.getState(), ""),
            Objects.toString(l.getPostcode(), "")));
    m.put("coverage", l.getCoverageSuburb());
    m.put("availability", l.getAvailability());
    m.put(
        "pricing",
        l.getPricingType()
            + " "
            + Objects.toString(l.getRateAmount(), "")
            + " "
            + l.getCurrencyCode());
    m.put("views", l.getViews());
    m.put("createdAt", l.getCreatedAt());
    m.put("dietaryOptions", new ArrayList<>(l.getDietaryOptions()));
    m.put(
        "images",
        em
            .createQuery(
                "select i from ListingImage i where i.listing.id=:id order by i.sortOrder",
                ListingImage.class)
            .setParameter("id", id)
            .getResultList()
            .stream()
            .map(i -> "/api/v1/listings/images/" + i.getId())
            .toList());
    return m;
  }
}
