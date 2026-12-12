package com.drukconnect.drukconnect.service.advertisement;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.drukconnect.drukconnect.common.ApiException;
import com.drukconnect.drukconnect.dto.advertisement.AdvertisementRequest;
import com.drukconnect.drukconnect.entity.authentication.User;
import com.drukconnect.drukconnect.enums.authentication.*;
import com.drukconnect.drukconnect.repository.advertisement.*;
import com.drukconnect.drukconnect.repository.authentication.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:ads_test;DB_CLOSE_DELAY=-1",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.jpa.hibernate.ddl-auto=create-drop",
      "spring.flyway.enabled=false",
      "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
      "app.mail.enabled=false",
      "app.sms.enabled=false"
    })
class AdvertisementIntegrationTest {
  static Path dir;

  static {
    try {
      dir = Files.createTempDirectory("marketplace-ads-test");
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  @DynamicPropertySource
  static void props(DynamicPropertyRegistry r) {
    r.add("AD_IMAGES_DIR", () -> dir.toString());
  }

  @Autowired AdvertisementService service;
  @Autowired AdvertisementRepository ads;
  @Autowired AdvertisementImageRepository images;
  @Autowired UserRepository users;
  @MockitoBean UserRoleRepository roles;
  @Autowired org.springframework.web.context.WebApplicationContext context;
  User admin;

  @BeforeEach
  void setup() {
    images.deleteAll();
    ads.deleteAll();
    admin = new User();
    admin.setFirstName("Admin");
    admin.setLastName("Test");
    admin.setEmail(UUID.randomUUID() + "@example.com");
    admin.setPhoneNumber(UUID.randomUUID().toString().substring(0, 18));
    admin.setPasswordHash("test");
    admin.setStatus(UserStatus.ACTIVE);
    admin.setAccessType(AccessTypeEnum.BUYER);
    users.saveAndFlush(admin);
    when(roles.findRoleCodesByUserId(admin.getId())).thenReturn(List.of("ADMIN"));
  }

  AdvertisementRequest data(
      boolean active, int order, Instant start, Instant end, List<UUID> keep, Long version) {
    return new AdvertisementRequest(
        "Community ad",
        "Description",
        "Learn more",
        "https://example.com",
        active,
        order,
        start,
        end,
        keep,
        version);
  }

  MockMultipartFile photo() {
    return new MockMultipartFile(
        "images",
        "photo.png",
        "image/png",
        Base64.getDecoder()
            .decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aX1sAAAAASUVORK5CYII="));
  }

  @Test
  void draftPhotosRequireAdminAndPublishingExposesMultipleOrderedAds() {
    var draft =
        service.save(
            admin.getId(), null, data(false, 2, null, null, null, null), List.of(photo(), photo()));
    assertTrue(service.published().isEmpty());
    UUID image = draft.images().getFirst().id();
    assertThrows(ApiException.class, () -> service.image(null, image));
    assertTrue(service.image(admin.getId(), image).resource().exists());
    var published =
        service.save(
            admin.getId(), draft.id(), data(true, 2, null, null, null, draft.version()), List.of());
    var first =
        service.save(admin.getId(), null, data(true, 1, null, null, null, null), List.of(photo()));
    assertEquals(
        List.of(first.id(), published.id()),
        service.published().stream().map(AdvertisementService.Ad::id).toList());
    assertTrue(service.image(null, image).resource().exists());
  }

  @Test
  void scheduledAndExpiredAdvertisementsStayPrivate() {
    service.save(
        admin.getId(),
        null,
        data(true, 0, Instant.now().plusSeconds(3600), null, null, null),
        List.of());
    service.save(
        admin.getId(),
        null,
        data(true, 1, null, Instant.now().minusSeconds(1), null, null),
        List.of());
    assertTrue(service.published().isEmpty());
    assertEquals(2, service.all(admin.getId(), 1, 20).total());
  }

  @Test
  void updateRetainsSelectedPhotosAndDeleteRemovesFilesAfterCommit() {
    var a =
        service.save(
            admin.getId(), null, data(true, 0, null, null, null, null), List.of(photo(), photo()));
    var removed = images.findById(a.images().getFirst().id()).orElseThrow();
    var updated =
        service.save(
            admin.getId(),
            a.id(),
            data(true, 0, null, null, List.of(a.images().getLast().id()), a.version()),
            List.of(photo()));
    assertEquals(2, updated.images().size());
    assertFalse(images.existsById(removed.getId()));
    assertFalse(Files.exists(dir.resolve(removed.getImagePath())));
    var paths =
        images.findByAdvertisementIdOrderBySortOrder(a.id()).stream()
            .map(i -> dir.resolve(i.getImagePath()))
            .toList();
    service.delete(admin.getId(), a.id());
    assertFalse(ads.existsById(a.id()));
    assertTrue(paths.stream().noneMatch(Files::exists));
  }

  @Test
  void rejectsStaleEditsForeignPhotosUnsafeLinksAndFakeImages() {
    var a =
        service.save(admin.getId(), null, data(false, 0, null, null, null, null), List.of(photo()));
    var changed =
        service.save(
            admin.getId(), a.id(), data(true, 0, null, null, null, a.version()), List.of());
    assertThrows(
        ApiException.class,
        () ->
            service.save(
                admin.getId(), a.id(), data(false, 0, null, null, null, a.version()), List.of()));
    assertThrows(
        ApiException.class,
        () ->
            service.save(
                admin.getId(),
                a.id(),
                data(false, 0, null, null, List.of(UUID.randomUUID()), changed.version()),
                List.of()));
    for (String url :
        List.of("//evil.example", "javascript:alert(1)", "https://user:pass@example.com"))
      assertThrows(
          ApiException.class,
          () ->
              service.save(
                  admin.getId(),
                  null,
                  new AdvertisementRequest(
                      "Ad", null, "Open", url, true, 0, null, null, null, null),
                  List.of()));
    assertThrows(
        ApiException.class,
        () ->
            service.save(
                admin.getId(),
                null,
                data(true, 0, null, null, null, null),
                List.of(
                    new MockMultipartFile("images", "fake.png", "image/png", new byte[] {1, 2}))));
  }

  @Test
  void nonAdminCannotManageAds() {
    when(roles.findRoleCodesByUserId(admin.getId())).thenReturn(List.of("BUYER"));
    assertThrows(ApiException.class, () -> service.all(admin.getId(), 1, 20));
    assertThrows(
        ApiException.class,
        () -> service.save(admin.getId(), null, data(true, 0, null, null, null, null), List.of()));
  }

  @Test
  void publicReadsNeedNoLoginButAdminRoutesRequireCurrentAdmin() throws Exception {
    var mvc =
        org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(context)
            .apply(
                org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers
                    .springSecurity())
            .build();
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                "/api/v1/public/advertisements"))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                "/api/v1/admin/advertisements"))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                .isUnauthorized());
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/admin/advertisements")
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.jwt()
                        .jwt(j -> j.subject(admin.getId().toString()))))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                .isForbidden());
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/admin/advertisements")
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.jwt()
                        .jwt(j -> j.subject(admin.getId().toString()))
                        .authorities(
                            new org.springframework.security.core.authority.SimpleGrantedAuthority(
                                "ROLE_ADMIN"))))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
  }

  @Test
  void onePhotoIsEnoughAndButtonFieldsAreOptional() {
    for (var button :
        List.of(
            new String[] {null, null},
            new String[] {"Details", null},
            new String[] {null, "https://example.com"})) {
      var request =
          new AdvertisementRequest(
              "Single photo ad",
              "Description",
              button[0],
              button[1],
              true,
              0,
              null,
              null,
              null,
              null);
      var ad = service.save(admin.getId(), null, request, List.of(photo()));
      assertEquals(1, ad.images().size());
      assertEquals(button[0], ad.actionLabel());
      assertEquals(button[1], ad.actionUrl());
    }
    assertEquals(3, service.published().size());
  }
}
