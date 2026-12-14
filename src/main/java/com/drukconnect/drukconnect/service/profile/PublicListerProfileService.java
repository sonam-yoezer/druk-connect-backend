package com.drukconnect.drukconnect.service.profile;

import com.drukconnect.drukconnect.common.ApiException;
import com.drukconnect.drukconnect.dto.listing.PagedListingResponse;
import com.drukconnect.drukconnect.enums.authentication.*;
import com.drukconnect.drukconnect.enums.listing.ListingStatus;
import com.drukconnect.drukconnect.repository.authentication.*;
import com.drukconnect.drukconnect.repository.listing.ListingRepository;
import com.drukconnect.drukconnect.service.listing.ListingService;
import com.drukconnect.drukconnect.service.moderation.ListerRestrictionService;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PublicListerProfileService {
  private final UserRepository users;
  private final ListingRepository listings;
  private final ListingService listingService;
  private final VouchRepository vouches;
  private final ListerRestrictionService restrictions;

  public PublicListerProfileService(
      UserRepository users,
      ListingRepository listings,
      ListingService listingService,
      VouchRepository vouches,
      ListerRestrictionService restrictions) {
    this.users = users;
    this.listings = listings;
    this.listingService = listingService;
    this.vouches = vouches;
    this.restrictions = restrictions;
  }

  public record Profile(
      UUID id,
      String name,
      String bio,
      String location,
      String state,
      String profileImageUrl,
      String email,
      String phoneNumber,
      Instant memberSince,
      long activeVouches,
      PagedListingResponse listings) {}

  @Transactional(readOnly = true)
  public Profile get(UUID id, int page, int size) { return load(id, page, size, false); }
  @Transactional(readOnly = true)
  public Profile getForMember(UUID viewer, UUID id, int page, int size) {
    users.findById(viewer).filter(u -> u.getStatus() == UserStatus.ACTIVE).orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,"ACTIVE_ACCOUNT_REQUIRED","Sign in with an active account."));
    return load(id, page, size, true);
  }
  private Profile load(UUID id, int page, int size, boolean includeContact) {
    if (page < 1 || size < 1 || size > 24)
      throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGINATION", "Invalid pagination.");
    var u =
        users
            .findById(id)
            .filter(
                x ->
                    x.getAccessType() == AccessTypeEnum.LISTER
                        && x.getStatus() == UserStatus.ACTIVE)
            .orElseThrow(this::missing);
    if (restrictions.isRestricted(id)) throw missing();
    var entries =
        listings.findAll(
            (root, query, cb) ->
                cb.and(
                    cb.equal(root.get("lister").get("id"), id),
                    cb.equal(root.get("status"), ListingStatus.ACTIVE)),
            PageRequest.of(
                page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id"))));
    return new Profile(
        u.getId(),
        u.getFirstName() + " " + u.getLastName(),
        u.getBio(),
        u.getLocation(),
        u.getState(),
        u.getProfileImageUrl(),
        includeContact ? u.getPublicEmail() : null,
        includeContact ? u.getPublicPhoneNumber() : null,
        u.getCreatedAt(),
        vouches.countActiveVouchesByUserId(id),
        listingService.toPagedResponse(entries));
  }

  private ApiException missing() {
    return new ApiException(
        HttpStatus.NOT_FOUND, "LISTER_PROFILE_NOT_FOUND", "This lister profile is not available.");
  }
}
