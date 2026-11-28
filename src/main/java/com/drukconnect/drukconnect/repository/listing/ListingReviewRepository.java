package com.drukconnect.drukconnect.repository.listing;


import com.drukconnect.drukconnect.entity.listing.ListingReview;
import com.drukconnect.drukconnect.enums.listing.ReviewStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ListingReviewRepository
        extends JpaRepository<ListingReview, UUID> {

    interface RatingStats {
        long getReviewCount();
        Double getAverageRating();
    }
    interface ListingRatingStats extends RatingStats { UUID getListingId(); }

    @Query("""
        select count(r) as reviewCount, avg(r.rating) as averageRating
        from ListingReview r where r.listing.id = :listingId and r.status = :status
        """)
    RatingStats getRatingStats(@Param("listingId") UUID listingId, @Param("status") ReviewStatus status);

    @Query("""
        select r.listing.id as listingId, count(r) as reviewCount, avg(r.rating) as averageRating
        from ListingReview r where r.listing.id in :listingIds and r.status = :status
        group by r.listing.id
        """)
    List<ListingRatingStats> getRatingStatsForListings(@Param("listingIds") Collection<UUID> listingIds,
            @Param("status") ReviewStatus status);

    long countByListingIdAndStatus(
            UUID listingId,
            ReviewStatus status
    );

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"reviewer", "tags"})
    List<ListingReview>
    findByListingIdAndStatusOrderBySubmittedAtDesc(
            UUID listingId,
            ReviewStatus status
    );

    Page<ListingReview>
    findByStatusOrderBySubmittedAtAsc(
            ReviewStatus status,
            Pageable pageable
    );

    boolean
    existsByListingIdAndReviewerIdAndStatusIn(
            UUID listingId,
            UUID reviewerId,
            Collection<ReviewStatus> statuses
    );

    @Query("""
            SELECT AVG(r.rating)
            FROM ListingReview r
            WHERE r.listing.id = :listingId
            AND r.status = :status
            """)
    Double getAverageRating(
            @Param("listingId")
            UUID listingId,

            @Param("status")
            ReviewStatus status
    );
    interface DashboardReviewStats {
        long getApprovedReviewCount();
        Double getAverageRating();
    }

    @Query("""
        select count(r) as approvedReviewCount, avg(r.rating) as averageRating
        from ListingReview r
        where r.listing.lister.id = :listerId and r.listing.status <> :deleted
          and r.status = :approved
        """)
    DashboardReviewStats getDashboardStats(@Param("listerId") UUID listerId,
            @Param("deleted") com.drukconnect.drukconnect.enums.listing.ListingStatus deleted,
            @Param("approved") ReviewStatus approved);

}