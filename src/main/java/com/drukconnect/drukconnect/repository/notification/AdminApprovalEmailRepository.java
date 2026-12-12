package com.drukconnect.drukconnect.repository.notification;

import com.drukconnect.drukconnect.entity.notification.AdminApprovalEmail;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;

public interface AdminApprovalEmailRepository extends JpaRepository<AdminApprovalEmail, UUID> {
  boolean existsByEventKeyAndAdminUserId(String eventKey, UUID adminId);

  @Query(
      "select e.id from AdminApprovalEmail e where e.sentAt is null and e.cancelled=false and"
          + " e.nextAttemptAt<=:now order by e.createdAt")
  List<UUID> due(Instant now, Pageable pageable);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from AdminApprovalEmail e where e.id=:id")
  Optional<AdminApprovalEmail> lock(UUID id);
}
