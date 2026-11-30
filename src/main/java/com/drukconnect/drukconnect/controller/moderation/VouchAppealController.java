package com.drukconnect.drukconnect.controller.moderation;

import com.drukconnect.drukconnect.service.moderation.VouchAppealService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
public class VouchAppealController {
  @ModelAttribute
  public void noCache(jakarta.servlet.http.HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    response.setHeader("Referrer-Policy", "no-referrer");
  }

  private final VouchAppealService service;

  public VouchAppealController(VouchAppealService service) {
    this.service = service;
  }

  public record Submission(@NotBlank @Size(max = 3000) String reason) {}

  public record Decision(@NotBlank String action, @NotBlank @Size(max = 1000) String reason) {}

  @GetMapping("/api/v1/public/vouch-appeal")
  public VouchAppealService.Form form(@RequestParam String token) {
    return service.byToken(token);
  }

  @PostMapping("/api/v1/public/vouch-appeal")
  public VouchAppealService.Form submit(
      @RequestParam String token, @Valid @RequestBody Submission request) {
    return service.submitToken(token, request.reason());
  }

  @GetMapping({"/api/v1/vouch-recovery/appeal", "/api/v1/vouch-appeals/me"})
  public VouchAppealService.Form mine(@AuthenticationPrincipal Jwt jwt) {
    return service.mine(UUID.fromString(jwt.getSubject()));
  }

  @PostMapping({"/api/v1/vouch-recovery/appeal", "/api/v1/vouch-appeals/me"})
  public VouchAppealService.Form submitMine(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Submission request) {
    return service.submitMine(UUID.fromString(jwt.getSubject()), request.reason());
  }

  @PostMapping("/api/v1/admin/vouch-appeals/{id}/moderate")
  public VouchAppealService.Form moderate(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID id,
      @Valid @RequestBody Decision request) {
    return service.moderate(
        UUID.fromString(jwt.getSubject()), id, request.action(), request.reason());
  }
}
