package com.drukconnect.drukconnect.controller.profile;

import com.drukconnect.drukconnect.enums.authentication.*;
import com.drukconnect.drukconnect.service.profile.AdminUserDirectoryService;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/users")
public class AdminUserDirectoryController {
  private final AdminUserDirectoryService users;

  public AdminUserDirectoryController(AdminUserDirectoryService users) {
    this.users = users;
  }

  @GetMapping
  public ResponseEntity<AdminUserDirectoryService.Page> list(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String state,
      @RequestParam(required = false) AccessTypeEnum accessType,
      @RequestParam(required = false) UserStatus status,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int size) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(
            users.list(
                UUID.fromString(jwt.getSubject()), q, state, accessType, status, page, size));
  }

  @GetMapping("/stats")
  public ResponseEntity<AdminUserDirectoryService.Stats> stats(@AuthenticationPrincipal Jwt jwt) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(users.stats(UUID.fromString(jwt.getSubject())));
  }

  @GetMapping("/{id}")
  public ResponseEntity<AdminUserDirectoryService.Detail> detail(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(users.detail(UUID.fromString(jwt.getSubject()), id));
  }
}
