package com.drukconnect.drukconnect.entity.advertisement;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Data
@Table(name = "advertisements")
public class Advertisement {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(columnDefinition = "CHAR(36)")
  private UUID id;

  @Column(nullable = false, length = 160)
  private String title;

  @Column(length = 2000)
  private String description;

  @Column(name = "action_label", length = 60)
  private String actionLabel;

  @Column(name = "action_url", length = 2000)
  private String actionUrl;

  @Column(nullable = false)
  private boolean active;

  @Column(name = "sort_order", nullable = false)
  private int sortOrder;

  @Column(name = "starts_at")
  private Instant startsAt;

  @Column(name = "ends_at")
  private Instant endsAt;

  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(name = "created_by", nullable = false, columnDefinition = "CHAR(36)")
  private UUID createdBy;

  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(name = "updated_by", nullable = false, columnDefinition = "CHAR(36)")
  private UUID updatedBy;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt = Instant.now();

  @Version
  @Column(nullable = false)
  private long version;

  public boolean published(Instant now) {
    return active
        && (startsAt == null || !startsAt.isAfter(now))
        && (endsAt == null || endsAt.isAfter(now));
  }
}
