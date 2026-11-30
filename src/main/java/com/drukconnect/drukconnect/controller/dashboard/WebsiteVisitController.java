package com.drukconnect.drukconnect.controller.dashboard;

import com.drukconnect.drukconnect.service.dashboard.WebsiteVisitService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
public class WebsiteVisitController {
  private final WebsiteVisitService service;

  public WebsiteVisitController(WebsiteVisitService service) {
    this.service = service;
  }

  public record Visit(@NotNull UUID visitorId) {}

  @PostMapping("/api/v1/public/visits")
  public ResponseEntity<Void> visit(@Valid @RequestBody Visit visit) {
    service.visit(visit.visitorId());
    return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
  }

  @GetMapping("/api/v1/admin/website-visits")
  public WebsiteVisitService.Analytics analytics(
      @AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "30") int days) {
    return service.analytics(UUID.fromString(jwt.getSubject()), days);
  }
}
