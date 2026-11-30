package com.drukconnect.drukconnect.entity.moderation;

import com.drukconnect.drukconnect.entity.authentication.User;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Data
@Table(
    name = "lister_vouch_appeals",
    uniqueConstraints = @UniqueConstraint(columnNames = {"lister_user_id", "withdrawal_count"}))
public class VouchAppeal {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(columnDefinition = "CHAR(36)")
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "lister_user_id", nullable = false)
  private User lister;

  @Column(name = "withdrawal_count", nullable = false)
  private long withdrawalCount;

  @Column(nullable = false, length = 30)
  private String status = "AWAITING_SUBMISSION";

  @Column(name = "appeal_reason", length = 3000)
  private String appealReason;

  @Column(name = "token_hash", length = 64, unique = true)
  private String tokenHash;

  @Column(name = "token_expires_at")
  private Instant tokenExpiresAt;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();

  @Column(name = "submitted_at")
  private Instant submittedAt;

  @Column(name = "moderated_at")
  private Instant moderatedAt;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "moderated_by_user_id")
  private User moderatedBy;

  @Column(name = "moderation_reason", length = 1000)
  private String moderationReason;
}
