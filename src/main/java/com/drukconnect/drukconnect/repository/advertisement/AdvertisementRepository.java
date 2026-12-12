package com.drukconnect.drukconnect.repository.advertisement;

import com.drukconnect.drukconnect.entity.advertisement.Advertisement;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;

public interface AdvertisementRepository extends JpaRepository<Advertisement, UUID> {
  @Query(
      "select a from Advertisement a where a.active=true and (a.startsAt is null or"
          + " a.startsAt<=:now) and (a.endsAt is null or a.endsAt>:now) order by"
          + " a.sortOrder,a.createdAt,a.id")
  List<Advertisement> published(Instant now);

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @Query("select a from Advertisement a where a.id=:id")
  Optional<Advertisement> lock(UUID id);
}
