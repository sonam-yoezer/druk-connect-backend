package com.drukconnect.drukconnect.controller.profile;

import com.drukconnect.drukconnect.service.profile.PublicListerProfileService;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController

public class PublicListerProfileController {
  private final PublicListerProfileService profiles;

  public PublicListerProfileController(PublicListerProfileService profiles) {
    this.profiles = profiles;
  }

  @GetMapping("/api/v1/public/listers/{id}")
  public ResponseEntity<PublicListerProfileService.Profile> get(
      @PathVariable UUID id,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "12") int size) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(profiles.get(id, page, size));
  }
  @GetMapping("/api/v1/listers/{id}/profile")
  public ResponseEntity<PublicListerProfileService.Profile> member(@org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.oauth2.jwt.Jwt jwt, @PathVariable UUID id, @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="12") int size) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(profiles.getForMember(UUID.fromString(jwt.getSubject()),id,page,size));
  }

}
