package com.drukconnect.drukconnect.entity.moderation;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(
    name = "website_visit_events",
    uniqueConstraints = @UniqueConstraint(columnNames = {"visit_date", "visitor_hash"}))
public class WebsiteVisitEvent {
  @Id
  @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.CHAR)
  @Column(columnDefinition = "CHAR(36)")
  private String id;

  @Column(name = "visit_date", nullable = false)
  private LocalDate visitDate;

  @Column(name = "visitor_hash", nullable = false, length = 64)
  private String visitorHash;
}
