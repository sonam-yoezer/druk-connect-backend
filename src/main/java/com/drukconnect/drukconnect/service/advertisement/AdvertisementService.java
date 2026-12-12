package com.drukconnect.drukconnect.service.advertisement;

import com.drukconnect.drukconnect.common.ApiException;
import com.drukconnect.drukconnect.dto.advertisement.AdvertisementRequest;
import com.drukconnect.drukconnect.entity.advertisement.*;
import com.drukconnect.drukconnect.repository.advertisement.*;
import com.drukconnect.drukconnect.service.moderation.AdminCaseService;
import java.net.URI;
import java.time.Instant;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AdvertisementService {
  private final AdvertisementRepository ads;
  private final AdvertisementImageRepository images;
  private final AdvertisementImageStorage storage;
  private final AdminCaseService admins;

  public AdvertisementService(
      AdvertisementRepository ads,
      AdvertisementImageRepository images,
      AdvertisementImageStorage storage,
      AdminCaseService admins) {
    this.ads = ads;
    this.images = images;
    this.storage = storage;
    this.admins = admins;
  }

  public record Photo(UUID id, String imageUrl) {}

  public record Ad(
      UUID id,
      String title,
      String description,
      String actionLabel,
      String actionUrl,
      boolean active,
      int sortOrder,
      Instant startsAt,
      Instant endsAt,
      Instant createdAt,
      Instant updatedAt,
      long version,
      List<Photo> images) {}

  public record AdPage(List<Ad> advertisements, long total, int page, int totalPages) {}

  public record Image(Resource resource, String contentType) {}

  private ApiException bad(String message) {
    return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ADVERTISEMENT", message);
  }

  private List<Ad> map(List<Advertisement> records) {
    if (records.isEmpty()) return List.of();
    var grouped =
        images.forAds(records.stream().map(Advertisement::getId).toList()).stream()
            .collect(java.util.stream.Collectors.groupingBy(i -> i.getAdvertisement().getId()));
    return records.stream()
        .map(
            a ->
                new Ad(
                    a.getId(),
                    a.getTitle(),
                    a.getDescription(),
                    a.getActionLabel(),
                    a.getActionUrl(),
                    a.isActive(),
                    a.getSortOrder(),
                    a.getStartsAt(),
                    a.getEndsAt(),
                    a.getCreatedAt(),
                    a.getUpdatedAt(),
                    a.getVersion(),
                    grouped.getOrDefault(a.getId(), List.of()).stream()
                        .map(
                            i ->
                                new Photo(
                                    i.getId(), "/api/v1/public/advertisements/images/" + i.getId()))
                        .toList()))
        .toList();
  }

  @Transactional(readOnly = true)
  public List<Ad> published() {
    return map(ads.published(Instant.now()));
  }

  @Transactional(readOnly = true)
  public AdPage all(UUID admin, int page, int size) {
    admins.requireAdmin(admin);
    if (page < 1 || size < 1 || size > 50) throw bad("Invalid pagination");
    var result =
        ads.findAll(
            PageRequest.of(
                page - 1,
                size,
                Sort.by("sortOrder")
                    .ascending()
                    .and(Sort.by("createdAt").descending())
                    .and(Sort.by("id"))));
    return new AdPage(
        map(result.getContent()), result.getTotalElements(), page, result.getTotalPages());
  }

  @Transactional
  public Ad save(UUID admin, UUID id, AdvertisementRequest request, List<MultipartFile> files) {
    admins.requireAdmin(admin);
    validate(request);
    var a =
        id == null
            ? new Advertisement()
            : ads.lock(id)
                .orElseThrow(
                    () ->
                        new ApiException(
                            HttpStatus.NOT_FOUND,
                            "ADVERTISEMENT_NOT_FOUND",
                            "Advertisement not found"));
    if (id != null && (request.version() == null || request.version() != a.getVersion()))
      throw new ApiException(
          HttpStatus.CONFLICT,
          "ADVERTISEMENT_CHANGED",
          "Another admin changed this advertisement. Reload before saving.");
    var old =
        id == null
            ? List.<AdvertisementImage>of()
            : images.findByAdvertisementIdOrderBySortOrder(id);
    Set<UUID> keep =
        request.keepImageIds() == null
            ? old.stream()
                .map(AdvertisementImage::getId)
                .collect(java.util.stream.Collectors.toSet())
            : new LinkedHashSet<>(request.keepImageIds());
    if (keep.size()
            != (request.keepImageIds() == null ? keep.size() : request.keepImageIds().size())
        || !old.stream()
            .map(AdvertisementImage::getId)
            .collect(java.util.stream.Collectors.toSet())
            .containsAll(keep)) throw bad("Image selection does not belong to this advertisement");
    List<MultipartFile> uploads = files == null ? List.of() : files;
    if (keep.size() + uploads.size() > 5) throw bad("Use up to 5 photos per advertisement");
    a.setTitle(request.title().trim());
    a.setDescription(trim(request.description()));
    a.setActionLabel(trim(request.actionLabel()));
    a.setActionUrl(trim(request.actionUrl()));
    a.setActive(request.active());
    a.setSortOrder(request.sortOrder());
    a.setStartsAt(request.startsAt());
    a.setEndsAt(request.endsAt());
    a.setUpdatedAt(Instant.now());
    a.setUpdatedBy(admin);
    if (id == null) a.setCreatedBy(admin);
    ads.saveAndFlush(a);
    List<String> created = new ArrayList<>(), removed = new ArrayList<>();
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCompletion(int status) {
            if (status != STATUS_COMMITTED)
              created.forEach(AdvertisementService.this::deleteQuietly);
          }

          @Override
          public void afterCommit() {
            removed.forEach(AdvertisementService.this::deleteQuietly);
          }
        });
    int position = 0;
    for (var image : old) {
      if (!keep.contains(image.getId())) {
        removed.add(image.getImagePath());
        images.delete(image);
      } else image.setSortOrder(position++);
    }
    for (var file : uploads) {
      validateImage(file);
      String path = storage.store(a.getId(), file);
      created.add(path);
      var image = new AdvertisementImage();
      image.setAdvertisement(a);
      image.setImagePath(path);
      image.setContentType(file.getContentType());
      image.setSortOrder(position++);
      images.save(image);
    }
    images.flush();
    return map(List.of(a)).getFirst();
  }

  @Transactional
  public void delete(UUID admin, UUID id) {
    admins.requireAdmin(admin);
    var a =
        ads.lock(id)
            .orElseThrow(
                () ->
                    new ApiException(
                        HttpStatus.NOT_FOUND,
                        "ADVERTISEMENT_NOT_FOUND",
                        "Advertisement not found"));
    var photos = images.findByAdvertisementIdOrderBySortOrder(id);
    List<String> paths = photos.stream().map(AdvertisementImage::getImagePath).toList();
    images.deleteAll(photos);
    images.flush();
    ads.delete(a);
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            paths.forEach(AdvertisementService.this::deleteQuietly);
          }
        });
  }

  @Transactional(readOnly = true)
  public Image image(UUID admin, UUID imageId) {
    if (admin != null) admins.requireAdmin(admin);
    var image =
        images
            .findById(imageId)
            .orElseThrow(
                () ->
                    new ApiException(
                        HttpStatus.NOT_FOUND,
                        "ADVERTISEMENT_IMAGE_NOT_FOUND",
                        "Advertisement image not found"));
    if (admin == null && !image.getAdvertisement().published(Instant.now()))
      throw new ApiException(
          HttpStatus.NOT_FOUND, "ADVERTISEMENT_IMAGE_NOT_FOUND", "Advertisement image not found");
    return new Image(storage.load(image.getImagePath()), image.getContentType());
  }

  private void validate(AdvertisementRequest r) {
    if (r.title() == null
        || r.title().isBlank()
        || r.title().length() > 160
        || r.sortOrder() < 0
        || r.sortOrder() > 100000) throw bad("Enter a title and valid display order");
    if (r.startsAt() != null && r.endsAt() != null && !r.startsAt().isBefore(r.endsAt()))
      throw bad("End date must be later than start date");
    String url = trim(r.actionUrl());
    if (url != null) {
      try {
        URI u = URI.create(url);
        if (url.chars().anyMatch(Character::isISOControl)
            || u.getUserInfo() != null
            || !(url.startsWith("/") && !url.startsWith("//") && !url.contains("\\")
                || u.getScheme() != null
                    && u.getHost() != null
                    && Set.of("http", "https").contains(u.getScheme().toLowerCase(Locale.ROOT))))
          throw bad("Use an http/https URL or a local page path");
      } catch (IllegalArgumentException e) {
        throw bad("Enter a valid button URL");
      }
    }
  }

  private void validateImage(MultipartFile file) {
    if (file == null
        || file.isEmpty()
        || file.getSize() > 5L * 1024 * 1024
        || !Set.of("image/jpeg", "image/png", "image/webp")
            .contains(Objects.toString(file.getContentType(), "")))
      throw bad("Upload JPEG, PNG or WebP photos up to 5 MB each");
    try (var in = ImageIO.createImageInputStream(file.getInputStream())) {
      if (in == null) throw bad("The image file could not be read");
      var readers = ImageIO.getImageReaders(in);
      if (!readers.hasNext()) throw bad("The image file could not be read");
      var reader = readers.next();
      try {
        reader.setInput(in);
        String format = reader.getFormatName().toLowerCase(Locale.ROOT);
        String expectedType =
            switch (format) {
              case "jpeg", "jpg" -> "image/jpeg";
              case "png" -> "image/png";
              case "webp" -> "image/webp";
              default -> "";
            };
        int width = reader.getWidth(0), height = reader.getHeight(0);
        if (!expectedType.equals(file.getContentType())
            || width < 1
            || height < 1
            || (long) width * height > 24_000_000)
          throw bad("Use a supported photo up to 24 megapixels");
      } finally {
        reader.dispose();
      }
    } catch (java.io.IOException e) {
      throw bad("The image file could not be read");
    }
  }

  private String trim(String s) {
    return s == null || s.isBlank() ? null : s.trim();
  }

  private void deleteQuietly(String path) {
    try {
      storage.delete(path);
    } catch (Exception failure) {
      org.slf4j.LoggerFactory.getLogger(getClass())
          .warn("Could not clean up an advertisement photo");
    }
  }
}
