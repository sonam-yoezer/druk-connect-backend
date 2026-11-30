package com.drukconnect.drukconnect.entity.moderation;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Data
@Table(name = "vouch_appeal_decisions")
public class VouchAppealDecision {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(columnDefinition = "CHAR(36)")
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "appeal_id", nullable = false)
  private VouchAppeal appeal;

  @Column(name = "appeal_reason", nullable = false, length = 3000)
  private String appealReason;

  @Column(nullable = false, length = 30)
  private String status;

  @Column(nullable = false, length = 1000)
  private String reason;

  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(name = "admin_user_id", nullable = false, columnDefinition = "CHAR(36)")
  private UUID adminUserId;

  @Column(name = "changed_at", nullable = false)
  private Instant changedAt = Instant.now();
}
