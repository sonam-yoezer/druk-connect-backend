package com.drukconnect.drukconnect.service.listing;

import com.drukconnect.drukconnect.entity.authentication.*;
import com.drukconnect.drukconnect.entity.listing.*;
import com.drukconnect.drukconnect.enums.authentication.*;
import com.drukconnect.drukconnect.enums.listing.*;
import com.drukconnect.drukconnect.repository.authentication.*;
import com.drukconnect.drukconnect.repository.listing.*;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:listing_read_perf;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.jpa.properties.hibernate.generate_statistics=true", "app.mail.enabled=false", "app.sms.enabled=false",
    "logging.level.org.hibernate.stat=OFF", "logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=OFF"
})
class ListingReadPerformanceIntegrationTest {
    @Autowired ListingService service;
    @Autowired ListingRepository listings;
    @Autowired ListingImageRepository images;
    @Autowired ListingReviewRepository reviews;
    @Autowired UserRepository users;
    @Autowired VouchRepository vouches;
    @Autowired VouchRequestRepository requests;
    @Autowired EntityManagerFactory factory;
    @Autowired org.springframework.web.context.WebApplicationContext context;
    Statistics statistics;
    @BeforeEach void setup() { statistics = factory.unwrap(SessionFactory.class).getStatistics(); }

    @Test void detailReadQueryCountDoesNotGrowWithReviewersOrVouchers() {
        User owner = user(AccessTypeEnum.LISTER);
        owner.setShowEmail(false); owner.setShowPhoneNumber(false); users.saveAndFlush(owner);
        Listing listing = listing(owner,"Performance detail");
        for (int i=0;i<8;i++) {
            var review = new ListingReview(); review.setListing(listing); review.setReviewer(user(AccessTypeEnum.BUYER));
            review.setRating(i%2==0?3:4); review.setComment("Review "+i); review.setStatus(ReviewStatus.APPROVED);
            review.setTags(new HashSet<>(Set.of("Friendly","Helpful"))); reviews.saveAndFlush(review);
            User voucher = user(AccessTypeEnum.BUYER);
            var request = new VouchRequestEntity(); request.setRequester(owner); request.setTarget(voucher);
            request.setMessage("Vouch"); request.setStatus(VouchRequestStatus.ACCEPTED); requests.saveAndFlush(request);
            var vouch = new Vouch(); vouch.setVoucherUser(voucher); vouch.setVouchedUser(owner); vouch.setRequest(request);
            vouch.setStatus(VouchStatus.ACTIVE); vouches.saveAndFlush(vouch);
        }
        statistics.clear();
        var result = service.getById(listing.getId(),null);
        long count = statistics.getPrepareStatementCount();
        System.out.println("PERFORMANCE_DETAIL_SQL="+count);
        assertTrue(count <= 5, "Detail query count must remain bounded, actual="+count);
        assertEquals(8,result.reviews().size()); assertEquals(8,result.lister().vouches().size());
        assertEquals(8,result.totalReviewer()); assertEquals(3.5,result.averageRating().doubleValue());
        assertEquals(4,result.averageRatingStar()); assertEquals(1,result.views());
        assertTrue(result.reviews().stream().allMatch(review -> review.tags().size()==2));
        assertNull(result.lister().email()); assertNull(result.lister().phoneNumber()); assertNull(result.lister().whatsappLink());
        assertEquals(1,images.findByListingIdOrderBySortOrderAsc(listing.getId()).size());
        statistics.clear();
        var again = service.getById(listing.getId(),null);
        assertEquals(2,again.views());
    }
    @Test void browseReadQueryCountDoesNotGrowWithPageSize() {
        User owner = user(AccessTypeEnum.LISTER);
        for(int i=0;i<12;i++) {
            var listing = listing(owner,"Browse performance "+i);
            if (i==11) {
                for (int rating : new int[]{3,4}) {
                    var review = new ListingReview(); review.setListing(listing); review.setReviewer(user(AccessTypeEnum.BUYER));
                    review.setRating(rating); review.setComment("Batch rating"); review.setStatus(ReviewStatus.APPROVED); reviews.saveAndFlush(review);
                }
            }
        }
        statistics.clear();
        var result = service.getAll(1,5);
        long count = statistics.getPrepareStatementCount();
        System.out.println("PERFORMANCE_BROWSE_SQL="+count);
        assertTrue(count <= 4, "Browse query count must remain bounded, actual="+count);
        assertEquals(5,result.listings().size());
        assertTrue(result.listings().stream().allMatch(value -> value.images().size()==1));
        assertTrue(result.listings().stream().anyMatch(value -> value.totalReviewer()==2 && value.averageRating().doubleValue()==3.5));
        statistics.clear();
        var searched = service.searchListings(null,null,null,null,"Browse performance",1,5);
        assertEquals(5,searched.listings().size());
        assertTrue(statistics.getPrepareStatementCount() <= 4, "Filtered search must also use batched reads");
    }
    @Test void publicDetailReturnsTimingAndAlwaysReadsCurrentContactPrivacy() throws Exception {
        User owner = user(AccessTypeEnum.LISTER);
        Listing listing = listing(owner,"Fresh privacy");
        var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(context)
                .apply(org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity()).build();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/listings/"+listing.getId()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().exists("Server-Timing"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control","no-store"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.lister.email").value(owner.getEmail()));
        owner.setShowEmail(false); owner.setShowPhoneNumber(false); users.saveAndFlush(owner);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/listings/"+listing.getId()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.lister.email").doesNotExist())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.lister.whatsappLink").doesNotExist())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.views").value(2));
        listing.setStatus(ListingStatus.INACTIVE); listing.setViews(2L); listings.saveAndFlush(listing);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/listings/"+listing.getId()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNotFound());
        assertEquals(2,listings.findById(listing.getId()).orElseThrow().getViews());
    }
    User user(AccessTypeEnum type) {
        User value = new User(); value.setFirstName("Performance"); value.setLastName("Member");
        value.setEmail(UUID.randomUUID()+"@example.com"); value.setPhoneNumber(UUID.randomUUID().toString().substring(0,18));
        value.setPasswordHash("test-only"); value.setAccessType(type); value.setStatus(UserStatus.ACTIVE); return users.saveAndFlush(value);
    }
    Listing listing(User owner,String title) {
        Listing value = new Listing(); value.setLister(owner); value.setListingTitle(title); value.setListingCategory("Catering");
        value.setDescription("Description"); value.setServiceType("Cooking"); value.setSuburb("Parramatta");
        value.setState("NSW"); value.setPostcode("2150"); value.setAvailability("MONDAY"); value.setPricingType(ListingPricingType.FREE);
        value.setDietaryOptions(new HashSet<>(Set.of("Vegetarian","Vegan"))); listings.saveAndFlush(value);
        ListingImage image = new ListingImage(); image.setListing(value); image.setImagePath("test/image.png");
        image.setContentType("image/png"); image.setOriginalFilename("image.png"); image.setSortOrder(0); images.saveAndFlush(image);
        return value;
    }
}
