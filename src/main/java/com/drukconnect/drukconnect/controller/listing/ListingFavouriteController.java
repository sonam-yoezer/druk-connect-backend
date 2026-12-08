package com.drukconnect.drukconnect.controller.listing;

import com.drukconnect.drukconnect.common.ApiException;
import com.drukconnect.drukconnect.dto.listing.PagedListingResponse;
import com.drukconnect.drukconnect.service.listing.ListingFavouriteService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Saved listings for the signed-in member. Every endpoint needs a normal access token. */
@RestController
@RequestMapping("/api/v1/favourites")
public class ListingFavouriteController {
    private final ListingFavouriteService service;

    public ListingFavouriteController(ListingFavouriteService service) {
        this.service = service;
    }

    /** Saved listings, most recently saved first, in the same shape as listing search. */
    @GetMapping
    public PagedListingResponse list(@AuthenticationPrincipal Jwt jwt,
                                     @RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        return service.list(userId(jwt), page, size);
    }

    /** Just the ids, so listing cards can show a filled heart without fetching every saved listing. */
    @GetMapping("/ids")
    public List<UUID> ids(@AuthenticationPrincipal Jwt jwt) {
        return service.savedIds(userId(jwt));
    }

    @PostMapping("/{listingId}")
    public ResponseEntity<Void> save(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID listingId) {
        try {
            service.save(userId(jwt), listingId);
        } catch (DataIntegrityViolationException alreadySaved) {
            // A second save raced the first; the listing is saved either way.
        }
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{listingId}")
    public ResponseEntity<Void> remove(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID listingId) {
        service.remove(userId(jwt), listingId);
        return ResponseEntity.noContent().build();
    }

    private UUID userId(Jwt jwt) {
        if (jwt == null) throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTHENTICATION_REQUIRED", "Sign in to continue");
        return UUID.fromString(jwt.getSubject());
    }
}
