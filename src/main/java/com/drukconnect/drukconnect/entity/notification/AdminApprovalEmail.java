package com.drukconnect.drukconnect.entity.notification;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Data
@Table(
    name = "admin_approval_emails",
    uniqueConstraints = @UniqueConstraint(columnNames = {"event_key", "admin_user_id"}))
public class AdminApprovalEmail {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(columnDefinition = "CHAR(36)")
  private UUID id;

  @Column(name = "event_key", nullable = false, length = 200)
  private String eventKey;

  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(name = "admin_user_id", nullable = false, columnDefinition = "CHAR(36)")
  private UUID adminUserId;

  @Column(nullable = false, length = 300)
  private String subject;

  @Column(nullable = false, columnDefinition = "TEXT")
  private String body;

  @Column(nullable = false)
  private int attempts;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();

  @Column(name = "next_attempt_at", nullable = false)
  private Instant nextAttemptAt = Instant.now();

  @Column(name = "sent_at")
  private Instant sentAt;

  @Column(name = "last_error", length = 200)
  private String lastError;

  @Column(nullable = false)
  private boolean cancelled;
}
