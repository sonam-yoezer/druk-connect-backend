package com.drukconnect.drukconnect.repository.listing;

import com.drukconnect.drukconnect.entity.listing.Listing;
import com.drukconnect.drukconnect.entity.listing.ListingFavourite;
import com.drukconnect.drukconnect.enums.listing.ListingStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.UUID;

public interface ListingFavouriteRepository extends JpaRepository<ListingFavourite, UUID> {

    boolean existsByUserIdAndListingId(UUID userId, UUID listingId);

    @Modifying
    @Query("delete from ListingFavourite f where f.user.id = :userId and f.listing.id = :listingId")
    int deleteByUserAndListing(@Param("userId") UUID userId, @Param("listingId") UUID listingId);

    /** Saved listings that are still live, most recently saved first. */
    @Query(value = """
        select f.listing from ListingFavourite f
        where f.user.id = :userId and f.listing.status = :status
        order by f.createdAt desc, f.id desc
        """,
        countQuery = """
        select count(f) from ListingFavourite f
        where f.user.id = :userId and f.listing.status = :status
        """)
    Page<Listing> findSavedListings(@Param("userId") UUID userId, @Param("status") ListingStatus status, Pageable pageable);

    /** Ids of every live listing the member saved, for filling in hearts on listing cards. */
    @Query("select f.listing.id from ListingFavourite f where f.user.id = :userId and f.listing.status = :status")
    List<UUID> findSavedListingIds(@Param("userId") UUID userId, @Param("status") ListingStatus status);
}
