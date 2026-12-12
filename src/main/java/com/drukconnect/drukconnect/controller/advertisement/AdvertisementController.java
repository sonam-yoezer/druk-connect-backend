package com.drukconnect.drukconnect.controller.advertisement;

import com.drukconnect.drukconnect.dto.advertisement.AdvertisementRequest;
import com.drukconnect.drukconnect.service.advertisement.AdvertisementService;
import jakarta.validation.Valid;
import java.util.*;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class AdvertisementController {
  private final AdvertisementService service;

  public AdvertisementController(AdvertisementService service) {
    this.service = service;
  }

  @GetMapping("/api/v1/public/advertisements")
  public ResponseEntity<List<AdvertisementService.Ad>> published() {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.published());
  }

  @GetMapping("/api/v1/admin/advertisements")
  public AdvertisementService.AdPage all(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int size) {
    return service.all(UUID.fromString(jwt.getSubject()), page, size);
  }

  @PostMapping(
      value = "/api/v1/admin/advertisements",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public AdvertisementService.Ad create(
      @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestPart("data") AdvertisementRequest data,
      @RequestPart(value = "images", required = false) List<MultipartFile> images) {
    return service.save(UUID.fromString(jwt.getSubject()), null, data, images);
  }

  @PutMapping(
      value = "/api/v1/admin/advertisements/{id}",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public AdvertisementService.Ad update(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID id,
      @Valid @RequestPart("data") AdvertisementRequest data,
      @RequestPart(value = "images", required = false) List<MultipartFile> images) {
    return service.save(UUID.fromString(jwt.getSubject()), id, data, images);
  }

  @DeleteMapping("/api/v1/admin/advertisements/{id}")
  public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    service.delete(UUID.fromString(jwt.getSubject()), id);
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/api/v1/public/advertisements/images/{id}")
  public ResponseEntity<Resource> image(@PathVariable UUID id) {
    return response(service.image(null, id));
  }

  @GetMapping("/api/v1/admin/advertisements/images/{id}")
  public ResponseEntity<Resource> adminImage(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    return response(service.image(UUID.fromString(jwt.getSubject()), id));
  }

  private ResponseEntity<Resource> response(AdvertisementService.Image i) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(i.contentType()))
        .cacheControl(CacheControl.noStore())
        .body(i.resource());
  }
}
