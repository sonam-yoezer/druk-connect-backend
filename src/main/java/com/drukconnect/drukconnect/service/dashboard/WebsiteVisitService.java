package com.drukconnect.drukconnect.service.dashboard;

import com.drukconnect.drukconnect.common.ApiException;
import com.drukconnect.drukconnect.service.moderation.AdminCaseService;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class WebsiteVisitService {
  private final JdbcTemplate db;
  private final TransactionTemplate tx;
  private final AdminCaseService admins;

  public WebsiteVisitService(
      JdbcTemplate db, PlatformTransactionManager manager, AdminCaseService admins) {
    this.db = db;
    this.tx = new TransactionTemplate(manager);
    this.admins = admins;
  }

  public void visit(UUID visitor) {
    LocalDate day = LocalDate.now(ZoneOffset.UTC);
    String hash;
    try {
      hash =
          HexFormat.of()
              .formatHex(
                  MessageDigest.getInstance("SHA-256")
                      .digest((day + ":" + visitor).getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
    try {
      tx.executeWithoutResult(
          s ->
              db.update(
                  "insert into website_visit_events(id,visit_date,visitor_hash) select ?,?,? where"
                      + " not exists(select 1 from website_visit_events where visit_date=? and"
                      + " visitor_hash=?)",
                  UUID.randomUUID().toString(),
                  day,
                  hash,
                  day,
                  hash));
    } catch (DuplicateKeyException ignored) {
      /* Concurrent duplicate visit already counted. */
    }
  }

  public record Point(LocalDate date, long visits, long cumulative) {}

  public record Analytics(String timezone, List<Point> days, long total, long periodTotal) {}

  public Analytics analytics(UUID admin, int days) {
    admins.requireAdmin(admin);
    if (days < 7 || days > 366)
      throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RANGE", "Choose 7 to 366 days");
    LocalDate to = LocalDate.now(ZoneOffset.UTC), from = to.minusDays(days - 1);
    var map = new HashMap<LocalDate, Long>();
    db.query(
        "select visit_date,count(*) as visits from website_visit_events where visit_date>=? and"
            + " visit_date<=? group by visit_date",
        rs -> {
          map.put(rs.getDate("visit_date").toLocalDate(), rs.getLong("visits"));
        },
        from,
        to);
    long
        before =
            db.queryForObject(
                "select count(*) from website_visit_events where visit_date<?", Long.class, from),
        total = before,
        period = 0;
    var result = new ArrayList<Point>();
    for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
      long n = map.getOrDefault(d, 0L);
      total += n;
      period += n;
      result.add(new Point(d, n, total));
    }
    return new Analytics("UTC", result, total, period);
  }
}
