package com.drukconnect.drukconnect.controller.moderation;

import com.drukconnect.drukconnect.service.moderation.*;
import java.io.IOException;
import java.time.LocalDate;
import java.util.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/cases")
public class AdminCaseController {
  private final AdminCaseService cases;
  private final AdminCaseExportService exports;

  public AdminCaseController(AdminCaseService cases, AdminCaseExportService exports) {
    this.cases = cases;
    this.exports = exports;
  }

  @GetMapping("/{kind}")
  public AdminCaseService.Page list(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable String kind,
      @RequestParam(defaultValue = "ALL") String status,
      @RequestParam(required = false) LocalDate from,
      @RequestParam(required = false) LocalDate to,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int size) {
    return cases.list(
        UUID.fromString(jwt.getSubject()), kind, status, from, to, page, Math.min(size, 50));
  }

  @GetMapping("/{kind}/export")
  public ResponseEntity<byte[]> export(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable String kind,
      @RequestParam(defaultValue = "ALL") String status,
      @RequestParam(required = false) LocalDate from,
      @RequestParam(required = false) LocalDate to,
      @RequestParam(defaultValue = "xlsx") String format)
      throws IOException {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + kind + "." + format)
        .contentType(
            MediaType.parseMediaType(
                format.equals("csv")
                    ? "text/csv;charset=UTF-8"
                    : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        .body(exports.export(UUID.fromString(jwt.getSubject()), kind, status, from, to, format));
  }

  @GetMapping("/feedback/{id}/history")
  public List<Map<String, Object>> history(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    return cases.feedbackHistory(UUID.fromString(jwt.getSubject()), id);
  }

  @GetMapping("/vouch-appeals/{id}/history")
  public List<Map<String, Object>> vouchHistory(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    return cases.vouchHistory(UUID.fromString(jwt.getSubject()), id);
  }

  @GetMapping("/service/{id}")
  public Map<String, Object> listing(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    return cases.listing(UUID.fromString(jwt.getSubject()), id);
  }
}
