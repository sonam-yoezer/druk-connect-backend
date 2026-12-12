package com.drukconnect.drukconnect.repository.advertisement;

import com.drukconnect.drukconnect.entity.advertisement.AdvertisementImage;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface AdvertisementImageRepository extends JpaRepository<AdvertisementImage, UUID> {
  List<AdvertisementImage> findByAdvertisementIdOrderBySortOrder(UUID id);

  @Query(
      "select i from AdvertisementImage i where i.advertisement.id in :ids order by"
          + " i.sortOrder,i.id")
  List<AdvertisementImage> forAds(Collection<UUID> ids);
}
