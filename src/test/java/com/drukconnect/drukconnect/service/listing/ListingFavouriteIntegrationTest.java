package com.drukconnect.drukconnect.service.listing;

import com.drukconnect.drukconnect.dto.listing.CreateListingRequest;
import com.drukconnect.drukconnect.entity.authentication.User;
import com.drukconnect.drukconnect.enums.authentication.AccessTypeEnum;
import com.drukconnect.drukconnect.enums.authentication.UserStatus;
import com.drukconnect.drukconnect.enums.listing.ListingPricingType;
import com.drukconnect.drukconnect.enums.listing.ListingStatus;
import com.drukconnect.drukconnect.repository.authentication.UserRepository;
import com.drukconnect.drukconnect.repository.listing.ListingFavouriteRepository;
import com.drukconnect.drukconnect.repository.listing.ListingRepository;
import com.drukconnect.drukconnect.service.authentication.AuditService;
import com.drukconnect.drukconnect.service.moderation.ListerRestrictionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:listing_favourite_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "app.mail.enabled=false", "app.sms.enabled=false"})
class ListingFavouriteIntegrationTest {
    static Path imageRoot;
    static { try { imageRoot = Files.createTempDirectory("druk-favourite-test-"); } catch (Exception e) { throw new RuntimeException(e); } }
    @DynamicPropertySource static void storage(DynamicPropertyRegistry registry) { registry.add("app.storage.listing-images-dir", () -> imageRoot.toString()); }

    @Autowired ListingService listingService;
    @Autowired ListingRepository listings;
    @Autowired ListingFavouriteRepository favourites;
    @Autowired UserRepository users;
    @Autowired WebApplicationContext context;
    @MockitoBean AuditService audit;
    @MockitoBean ListerRestrictionService restrictions;

    MockMvc mvc;
    User lister;
    User member;
    UUID listingId;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        lister = user(AccessTypeEnum.LISTER);
        member = user(AccessTypeEnum.BUYER);
        listingId = listing("Momo catering");
    }

    User user(AccessTypeEnum type) {
        User value = new User();
        value.setFirstName("Test");
        value.setLastName(type.name());
        value.setEmail(UUID.randomUUID() + "@example.com");
        value.setPhoneNumber(UUID.randomUUID().toString().substring(0, 18));
        value.setPasswordHash("test-only");
        value.setStatus(UserStatus.ACTIVE);
        value.setAccessType(type);
        return users.saveAndFlush(value);
    }

    UUID listing(String title) {
        var image = new MockMultipartFile("images", "photo.png", "image/png", new byte[]{1, 2, 3});
        return listingService.create(lister.getId(), new CreateListingRequest(title, "Catering", "Parramatta", "NSW", "2150",
                "Description", "Cooking", Set.of(), "MONDAY", ListingPricingType.FREE, null), List.of(image), null).id();
    }

    RequestPostProcessor as(User user) {
        return jwt().jwt(j -> j.subject(user.getId().toString()));
    }

    @Test
    void saveListAndRemoveAreIdempotent() throws Exception {
        mvc.perform(post("/api/v1/favourites/" + listingId).with(as(member))).andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/favourites/" + listingId).with(as(member))).andExpect(status().isNoContent());
        assertEquals(1, favourites.count());

        mvc.perform(get("/api/v1/favourites").with(as(member))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.listings[0].id").value(listingId.toString()))
                .andExpect(jsonPath("$.listings[0].listingTitle").value("Momo catering"))
                .andExpect(jsonPath("$.listings[0].images.length()").value(1));
        mvc.perform(get("/api/v1/favourites/ids").with(as(member))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0]").value(listingId.toString()));

        mvc.perform(delete("/api/v1/favourites/" + listingId).with(as(member))).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/favourites/" + listingId).with(as(member))).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/favourites").with(as(member))).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/favourites/ids").with(as(member))).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void newestSavedComesFirstAndMembersOnlySeeTheirOwn() throws Exception {
        UUID second = listing("House cleaning");
        mvc.perform(post("/api/v1/favourites/" + listingId).with(as(member))).andExpect(status().isNoContent());
        Thread.sleep(5);
        mvc.perform(post("/api/v1/favourites/" + second).with(as(member))).andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/favourites").with(as(member)))
                .andExpect(jsonPath("$.listings[0].id").value(second.toString()))
                .andExpect(jsonPath("$.listings[1].id").value(listingId.toString()));
        mvc.perform(get("/api/v1/favourites").with(as(user(AccessTypeEnum.BUYER))))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void pausedListingsDropOutAndComeBackWhenActiveAgain() throws Exception {
        mvc.perform(post("/api/v1/favourites/" + listingId).with(as(member))).andExpect(status().isNoContent());
        setStatus(ListingStatus.INACTIVE);
        mvc.perform(get("/api/v1/favourites").with(as(member))).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/favourites/ids").with(as(member))).andExpect(jsonPath("$.length()").value(0));
        // A listing that is not active cannot be newly saved either.
        mvc.perform(post("/api/v1/favourites/" + listingId).with(as(user(AccessTypeEnum.BUYER))))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("LISTING_NOT_FOUND"));

        setStatus(ListingStatus.ACTIVE);
        mvc.perform(get("/api/v1/favourites").with(as(member))).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void unknownListingIs404AndSignedOutIs401() throws Exception {
        mvc.perform(post("/api/v1/favourites/" + UUID.randomUUID()).with(as(member)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("LISTING_NOT_FOUND"));
        mvc.perform(get("/api/v1/favourites")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/favourites/" + listingId)).andExpect(status().isUnauthorized());
    }

    void setStatus(ListingStatus status) {
        var listing = listings.findById(listingId).orElseThrow();
        listing.setStatus(status);
        listings.saveAndFlush(listing);
    }
}
