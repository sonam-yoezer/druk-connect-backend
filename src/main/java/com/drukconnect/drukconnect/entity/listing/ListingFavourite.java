package com.drukconnect.drukconnect.entity.listing;

import com.drukconnect.drukconnect.entity.authentication.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;
import java.util.UUID;

/** A listing a member has saved. */
@Entity
@Table(name = "listing_favourites", uniqueConstraints = @UniqueConstraint(name = "uk_listing_favourite_user_listing", columnNames = {"user_id", "listing_id"}))
@Getter @Setter
public class ListingFavourite {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false) private User user;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "listing_id", nullable = false) private Listing listing;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
}
