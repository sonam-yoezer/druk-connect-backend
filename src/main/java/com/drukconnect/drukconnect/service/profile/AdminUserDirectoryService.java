package com.drukconnect.drukconnect.service.profile;

import com.drukconnect.drukconnect.common.*;
import com.drukconnect.drukconnect.entity.authentication.User;
import com.drukconnect.drukconnect.enums.authentication.*;
import com.drukconnect.drukconnect.repository.authentication.*;
import com.drukconnect.drukconnect.service.moderation.AdminCaseService;
import jakarta.persistence.*;
import jakarta.persistence.criteria.*;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminUserDirectoryService {
  @PersistenceContext private EntityManager em;
  private final UserRepository users;
  private final UserRoleRepository roles;
  private final AdminCaseService admins;

  public AdminUserDirectoryService(
      UserRepository users, UserRoleRepository roles, AdminCaseService admins) {
    this.users = users;
    this.roles = roles;
    this.admins = admins;
  }

  public record Row(
      UUID id,
      String firstName,
      String lastName,
      String email,
      String phoneNumber,
      AccessTypeEnum accessType,
      UserStatus status,
      String state,
      String profileImageUrl,
      Instant createdAt,
      Instant emailVerifiedAt,
      Instant phoneVerifiedAt,
      boolean showEmail,
      boolean showPhoneNumber) {}

  public record Detail(
      Row account,
      String bio,
      String location,
      Instant updatedAt,
      Instant lastLoginAt,
      List<String> roles) {}

  public record Page(List<Row> users, long total, int page, int totalPages) {}

  public record StateCount(String state, long total, long buyers, long listers) {}

  public record Stats(long total, long buyers, long listers, List<StateCount> states) {}

  private Row row(User u) {
    return new Row(
        u.getId(),
        u.getFirstName(),
        u.getLastName(),
        u.getEmail(),
        u.getPhoneNumber(),
        u.getAccessType(),
        u.getStatus(),
        u.getState(),
        u.getProfileImageUrl(),
        u.getCreatedAt(),
        u.getEmailVerifiedAt(),
        u.getPhoneVerifiedAt(),
        u.isShowEmail(),
        u.isShowPhoneNumber());
  }

  private List<Predicate> filter(
      CriteriaBuilder cb,
      Root<User> r,
      String q,
      String state,
      AccessTypeEnum type,
      UserStatus status) {
    List<Predicate> p = new ArrayList<>();
    if (q != null && !q.isBlank()) {
      String needle =
          "%"
              + q.trim()
                  .toLowerCase(Locale.ROOT)
                  .replace("\\", "\\\\")
                  .replace("%", "\\%")
                  .replace("_", "\\_")
              + "%";
      p.add(
          cb.or(
              cb.like(cb.lower(r.get("firstName")), needle, '\\'),
              cb.like(cb.lower(r.get("lastName")), needle, '\\'),
              cb.like(
                  cb.lower(cb.concat(cb.concat(r.get("firstName"), " "), r.get("lastName"))),
                  needle,
                  '\\'),
              cb.like(cb.lower(r.get("email")), needle, '\\'),
              cb.like(r.get("phoneNumber"), needle, '\\')));
    }
    if (state != null && !state.isBlank())
      p.add(
          state.equals("UNKNOWN")
              ? cb.isNull(r.get("state"))
              : cb.equal(r.get("state"), AustralianStates.require(state)));
    if (type != null) p.add(cb.equal(r.get("accessType"), type));
    if (status != null) p.add(cb.equal(r.get("status"), status));
    return p;
  }

  public Page list(
      UUID admin,
      String q,
      String state,
      AccessTypeEnum type,
      UserStatus status,
      int page,
      int size) {
    admins.requireAdmin(admin);
    if (page < 1 || size < 1 || size > 100 || q != null && q.length() > 200)
      throw new ApiException(
          HttpStatus.BAD_REQUEST, "INVALID_FILTER", "Use valid filters and pagination.");
    var cb = em.getCriteriaBuilder();
    var query = cb.createQuery(User.class);
    var root = query.from(User.class);
    query
        .where(filter(cb, root, q, state, type, status).toArray(Predicate[]::new))
        .orderBy(cb.desc(root.get("createdAt")), cb.desc(root.get("id")));
    var rows =
        em
            .createQuery(query)
            .setFirstResult((page - 1) * size)
            .setMaxResults(size)
            .getResultList()
            .stream()
            .map(this::row)
            .toList();
    var count = cb.createQuery(Long.class);
    var c = count.from(User.class);
    count
        .select(cb.count(c))
        .where(filter(cb, c, q, state, type, status).toArray(Predicate[]::new));
    long total = em.createQuery(count).getSingleResult();
    return new Page(rows, total, page, (int) Math.ceil((double) total / size));
  }

  public Detail detail(UUID admin, UUID id) {
    admins.requireAdmin(admin);
    var u =
        users
            .findById(id)
            .orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));
    return new Detail(
        row(u),
        u.getBio(),
        u.getLocation(),
        u.getUpdatedAt(),
        u.getLastLoginAt(),
        roles.findRoleCodesByUserId(id));
  }

  public Stats stats(UUID admin) {
    admins.requireAdmin(admin);
    var rows =
        em.createQuery(
                "select u.state,u.accessType,count(u) from User u group by u.state,u.accessType",
                Object[].class)
            .getResultList();
    Map<String, long[]> counts = new LinkedHashMap<>();
    for (String state : List.of("OUTSIDE", "ACT", "NSW", "NT", "QLD", "SA", "TAS", "VIC", "WA", "UNKNOWN"))
      counts.put(state, new long[3]);
    for (var r : rows) {
      var c = counts.get(r[0] == null ? "UNKNOWN" : r[0].toString());
      long n = ((Number) r[2]).longValue();
      c[0] += n;
      if (r[1] == AccessTypeEnum.BUYER) c[1] += n;
      else if (r[1] == AccessTypeEnum.LISTER) c[2] += n;
    }
    var states =
        counts.entrySet().stream()
            .map(e -> new StateCount(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2]))
            .toList();
    return new Stats(
        states.stream().mapToLong(StateCount::total).sum(),
        states.stream().mapToLong(StateCount::buyers).sum(),
        states.stream().mapToLong(StateCount::listers).sum(),
        states);
  }
}
