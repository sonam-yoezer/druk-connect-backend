package com.drukconnect.drukconnect.entity.feedback;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Data
@Table(name = "feedback_status_history")
public class FeedbackStatusHistory {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(columnDefinition = "CHAR(36)")
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "feedback_id", nullable = false)
  private PlatformFeedback feedback;

  @Column(name = "previous_status", nullable = false, length = 30)
  private String previousStatus;

  @Column(nullable = false, length = 30)
  private String status;

  @Column(nullable = false, length = 2000)
  private String reason;

  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(name = "admin_user_id", nullable = false, columnDefinition = "CHAR(36)")
  private UUID adminUserId;

  @Column(name = "changed_at", nullable = false)
  private Instant changedAt = Instant.now();
}
