package com.drukconnect.drukconnect.service.profile;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.drukconnect.drukconnect.common.*;
import com.drukconnect.drukconnect.dto.authentication.*;
import com.drukconnect.drukconnect.entity.authentication.*;
import com.drukconnect.drukconnect.entity.listing.Listing;
import com.drukconnect.drukconnect.enums.authentication.*;
import com.drukconnect.drukconnect.enums.listing.*;
import com.drukconnect.drukconnect.repository.authentication.*;
import com.drukconnect.drukconnect.repository.listing.ListingRepository;
import com.drukconnect.drukconnect.service.authentication.*;
import com.drukconnect.drukconnect.service.moderation.ListerRestrictionService;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:accounts_directory;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.jpa.hibernate.ddl-auto=create-drop",
      "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
      "spring.flyway.enabled=false",
      "app.mail.enabled=false",
      "app.sms.enabled=false",
      "app.auth.send-phone-otp=false",
      "app.auth.send-email-otp=false"
    })
@Transactional
class AccountDirectoryIntegrationTest {
  @Autowired AuthService auth;
  @Autowired UserRepository users;
  @Autowired RoleRepository roles;
  @Autowired AdminUserDirectoryService directory;
  @Autowired PublicListerProfileService profiles;
  @Autowired ListingRepository listings;
  @Autowired BuyerOfferedVouchService voluntary;
  @Autowired WebApplicationContext context;
  @MockitoBean UserRoleRepository assignments;
  @MockitoBean OtpService otp;
  @MockitoBean AuditService audit;
  @MockitoBean ListerRestrictionService restrictions;
  User admin;
  MockMvc mvc;

  @BeforeEach
  void setup() {
    var role = new Role();
    role.setCode("ENDUSER");
    role.setName("End user");
    role.setActive(true);
    roles.saveAndFlush(role);
    admin = user(AccessTypeEnum.BUYER, "ACT");
    when(assignments.findRoleCodesByUserId(admin.getId())).thenReturn(List.of("ADMIN"));
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
  }

  User user(AccessTypeEnum type, String state) {
    var u = new User();
    u.setFirstName("Test");
    u.setLastName("Member");
    u.setEmail(UUID.randomUUID() + "@example.com");
    u.setPhoneNumber(
        "+614"
            + String.format(
                "%08d", Math.abs(UUID.randomUUID().getLeastSignificantBits() % 100000000)));
    u.setPasswordHash("test-only");
    u.setAccessType(type);
    u.setStatus(UserStatus.ACTIVE);
    u.setState(state);
    return users.saveAndFlush(u);
  }

  SignupRequest signup(String phone, AccessTypeEnum type, String state) {
    return new SignupRequest(
        "New",
        "Member",
        UUID.randomUUID() + "@example.com",
        phone,
        "StrongPassword123!",
        type,
        true,
        null,
        state);
  }

  Listing listing(User lister, ListingStatus status) {
    var l = new Listing();
    l.setLister(lister);
    l.setListingTitle("Community cooking");
    l.setListingCategory("Food & Catering");
    l.setServiceType("Cooking");
    l.setDescription("Community meals");
    l.setSuburb("Sydney");
    l.setState("NSW");
    l.setPostcode("2000");
    l.setAvailability("MONDAY");
    l.setPricingType(ListingPricingType.FREE);
    l.setStatus(status);
    return listings.saveAndFlush(l);
  }

  @Test
  void samePhoneAllowsBuyerAndListerButRejectsSecondAccountOfSameType() {
    String phone = "+61412345678";
    var buyer =
        auth.signup(
            signup(phone, AccessTypeEnum.BUYER, "NSW"), new RequestMetadata("127.0.0.1", "test"));
    var lister =
        auth.signup(
            signup(phone, AccessTypeEnum.LISTER, "VIC"), new RequestMetadata("127.0.0.1", "test"));
    assertNotEquals(buyer.userId(), lister.userId());
    assertEquals(2, users.findByPhoneNumber(phone).size());
    var error =
        assertThrows(
            ApiException.class,
            () ->
                auth.signup(
                    signup(phone, AccessTypeEnum.BUYER, "NSW"),
                    new RequestMetadata("127.0.0.1", "test")));
    assertEquals("PHONE_ACCESS_TYPE_EXISTS", error.getCode());
    assertTrue(error.getMessage().contains("buyer"));
    assertEquals("VIC", users.findById(lister.userId()).orElseThrow().getState());
  }

  @Test
  void sharedPhoneLoginReturnsActionableMessage() {
    var buyer = user(AccessTypeEnum.BUYER, "NSW");
    var lister = user(AccessTypeEnum.LISTER, "VIC");
    lister.setPhoneNumber(buyer.getPhoneNumber());
    users.saveAndFlush(lister);
    var ex =
        assertThrows(
            ApiException.class,
            () ->
                auth.login(
                    new LoginRequest(buyer.getPhoneNumber(), "any-password"),
                    new RequestMetadata("127.0.0.1", "test")));
    assertEquals("PHONE_LOGIN_AMBIGUOUS", ex.getCode());
    assertTrue(ex.getMessage().contains("email"));
  }

  @Test
  void signupRequiresAValidStateAndNormalizesAustralianMobile() throws Exception {
    assertEquals("+61412345678", IdentityNormalizer.phone("0412 345 678"));
    String payload =
        "{\"firstName\":\"New\",\"lastName\":\"Member\",\"email\":\"new@example.com\",\"phoneNumber\":\"+61412345678\",\"password\":\"StrongPassword123!\",\"accessType\":\"BUYER\",\"communityGuidelinesAccepted\":true,\"state\":\"INVALID\"}";
    mvc.perform(post("/api/v1/auth/signup").contentType("application/json").content(payload))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details.state").exists());
  }

  @Test
  void adminCanSeePrivateContactsButBuyerAndStaleAdminCannot() throws Exception {
    var buyer = user(AccessTypeEnum.BUYER, "NSW");
    buyer.setShowEmail(false);
    buyer.setShowPhoneNumber(false);
    users.saveAndFlush(buyer);
    mvc.perform(get("/api/v1/admin/users")).andExpect(status().isUnauthorized());
    mvc.perform(
            get("/api/v1/admin/users").with(jwt().jwt(j -> j.subject(buyer.getId().toString()))))
        .andExpect(status().isForbidden());
    mvc.perform(
            get("/api/v1/admin/users")
                .with(
                    jwt()
                        .jwt(j -> j.subject(buyer.getId().toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
        .andExpect(status().isForbidden());
    mvc.perform(
            get("/api/v1/admin/users/" + buyer.getId())
                .with(
                    jwt()
                        .jwt(j -> j.subject(admin.getId().toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
        .andExpect(status().isOk())
        .andExpect(header().string("Cache-Control", "no-store"))
        .andExpect(jsonPath("$.account.email").value(buyer.getEmail()))
        .andExpect(jsonPath("$.account.phoneNumber").value(buyer.getPhoneNumber()))
        .andExpect(jsonPath("$.account.showEmail").value(false))
        .andExpect(jsonPath("$.passwordHash").doesNotExist())
        .andExpect(jsonPath("$.account.passwordHash").doesNotExist());
  }

  @Test
  void stateStatisticsIncludeUnknownAndDirectoryFiltersAndPagingWork() {
    user(AccessTypeEnum.BUYER, "NSW");
    user(AccessTypeEnum.LISTER, "NSW");
    user(AccessTypeEnum.LISTER, null);
    var stats = directory.stats(admin.getId());
    assertEquals(4, stats.total());
    var nsw =
        stats.states().stream().filter(s -> s.state().equals("NSW")).findFirst().orElseThrow();
    assertEquals(2, nsw.total());
    assertEquals(1, nsw.buyers());
    assertEquals(1, nsw.listers());
    assertEquals(
        1,
        stats.states().stream()
            .filter(s -> s.state().equals("UNKNOWN"))
            .findFirst()
            .orElseThrow()
            .total());
    assertEquals(
        1, directory.list(admin.getId(), null, "NSW", AccessTypeEnum.LISTER, null, 1, 20).total());
    var page = directory.list(admin.getId(), null, null, null, null, 2, 2);
    assertEquals(4, page.total());
    assertEquals(2, page.users().size());
  }

  @Test
  void publicProfileOnlyShowsLiveListingsAndRespectsContactPrivacy() throws Exception {
    var lister = user(AccessTypeEnum.LISTER, "NSW");
    lister.setShowEmail(false);
    lister.setShowPhoneNumber(false);
    users.saveAndFlush(lister);
    listing(lister, ListingStatus.ACTIVE);
    listing(lister, ListingStatus.INACTIVE);
    mvc.perform(get("/api/v1/public/listers/" + lister.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.listings.totalElements").value(1))
        .andExpect(jsonPath("$.email").isEmpty())
        .andExpect(jsonPath("$.phoneNumber").isEmpty())
        .andExpect(jsonPath("$.state").value("NSW"))
        .andExpect(jsonPath("$.passwordHash").doesNotExist());
    assertThrows(ApiException.class, () -> profiles.get(admin.getId(), 1, 12));
    when(restrictions.isRestricted(lister.getId())).thenReturn(true);
    assertThrows(ApiException.class, () -> profiles.get(lister.getId(), 1, 12));
  }

  @Test
  void twoAccountsWithOnePhoneCannotSelfVouch() {
    var buyer = user(AccessTypeEnum.BUYER, "NSW");
    var lister = user(AccessTypeEnum.LISTER, "NSW");
    lister.setPhoneNumber(buyer.getPhoneNumber());
    users.saveAndFlush(lister);
    var ex =
        assertThrows(ApiException.class, () -> voluntary.give(buyer.getId(), lister.getId(), null));
    assertEquals("SELF_VOUCH_NOT_ALLOWED", ex.getCode());
  }
 @Test void sharedProfilesKeepContactDetailsMembersOnlyAndRespectPrivacy() throws Exception {
  var lister=user(AccessTypeEnum.LISTER,"VIC");
  assertNull(profiles.get(lister.getId(),1,12).email());
  assertEquals(lister.getEmail(),profiles.getForMember(admin.getId(),lister.getId(),1,12).email());
  mvc.perform(get("/api/v1/listers/"+lister.getId()+"/profile")).andExpect(status().isUnauthorized());
  lister.setShowEmail(false);lister.setShowPhoneNumber(false);users.saveAndFlush(lister);
  assertNull(profiles.getForMember(admin.getId(),lister.getId(),1,12).email());
  assertNull(profiles.getForMember(admin.getId(),lister.getId(),1,12).phoneNumber());
 }

}
