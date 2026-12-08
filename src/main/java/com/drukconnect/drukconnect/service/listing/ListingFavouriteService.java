package com.drukconnect.drukconnect.service.listing;

import com.drukconnect.drukconnect.common.ApiException;
import com.drukconnect.drukconnect.dto.listing.PagedListingResponse;
import com.drukconnect.drukconnect.entity.listing.Listing;
import com.drukconnect.drukconnect.entity.listing.ListingFavourite;
import com.drukconnect.drukconnect.enums.listing.ListingStatus;
import com.drukconnect.drukconnect.repository.authentication.UserRepository;
import com.drukconnect.drukconnect.repository.listing.ListingFavouriteRepository;
import com.drukconnect.drukconnect.repository.listing.ListingRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Members save listings to come back to later. Saving and removing are idempotent, so a double tap
 * or a retried request never errors. Listings that are paused or deleted drop out of the saved list
 * (the row is kept, so they reappear if the lister makes them active again).
 */
@Service
public class ListingFavouriteService {
    private static final int MAX_PAGE_SIZE = 50;

    private final ListingFavouriteRepository favourites;
    private final ListingRepository listings;
    private final UserRepository users;
    private final ListingService listingService;

    public ListingFavouriteService(ListingFavouriteRepository favourites, ListingRepository listings,
                                   UserRepository users, ListingService listingService) {
        this.favourites = favourites;
        this.listings = listings;
        this.users = users;
        this.listingService = listingService;
    }

    @Transactional
    public void save(UUID userId, UUID listingId) {
        Listing listing = listings.findByIdAndStatus(listingId, ListingStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "LISTING_NOT_FOUND", "Listing not found"));
        if (favourites.existsByUserIdAndListingId(userId, listingId)) return;
        ListingFavourite favourite = new ListingFavourite();
        favourite.setUser(users.getReferenceById(userId));
        favourite.setListing(listing);
        favourite.setCreatedAt(Instant.now());
        // If two saves race, the unique key rejects the second; the controller treats that as saved.
        favourites.saveAndFlush(favourite);
    }

    @Transactional
    public void remove(UUID userId, UUID listingId) {
        favourites.deleteByUserAndListing(userId, listingId);
    }

    @Transactional(readOnly = true)
    public PagedListingResponse list(UUID userId, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        return listingService.toPagedResponse(
                favourites.findSavedListings(userId, ListingStatus.ACTIVE, PageRequest.of(safePage - 1, safeSize)));
    }

    @Transactional(readOnly = true)
    public List<UUID> savedIds(UUID userId) {
        return favourites.findSavedListingIds(userId, ListingStatus.ACTIVE);
    }
}
