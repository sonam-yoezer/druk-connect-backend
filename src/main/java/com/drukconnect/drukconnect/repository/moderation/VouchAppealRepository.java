package com.drukconnect.drukconnect.repository.moderation;

import com.drukconnect.drukconnect.entity.moderation.VouchAppeal;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VouchAppealRepository extends JpaRepository<VouchAppeal, UUID> {
  @org.springframework.data.jpa.repository.Query(
      """
      select case when count(w) >= 2 and count(w) not in
        (select a.withdrawalCount from VouchAppeal a where a.lister.id = :id and a.status = 'APPROVED')
      then true else false end
      from VouchWithdrawalRequest w where w.vouch.vouchedUser.id = :id and w.status = 'APPROVED'
      """)
  boolean requiresAppeal(@org.springframework.data.repository.query.Param("id") UUID id);

  Optional<VouchAppeal> findByListerIdAndWithdrawalCount(UUID id, long count);

  Optional<VouchAppeal> findByTokenHash(String hash);

  boolean existsByListerIdAndWithdrawalCountAndStatus(UUID id, long count, String status);
}
