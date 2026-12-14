package com.drukconnect.drukconnect.util;
import com.drukconnect.drukconnect.config.AppProperties;
import com.drukconnect.drukconnect.entity.authentication.User;
import com.drukconnect.drukconnect.entity.authentication.VouchRequestEntity;
import com.drukconnect.drukconnect.entity.listing.Listing;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.Duration;
import java.util.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BrandedEmailTest {
 JavaMailSender mail;
 @BeforeEach void setup(){mail=mock(JavaMailSender.class);when(mail.createMimeMessage()).thenAnswer(i->new MimeMessage(Session.getInstance(new Properties())));}
 MimeMessage sent(){var c=ArgumentCaptor.forClass(MimeMessage.class);verify(mail).send(c.capture());return c.getValue();}
 @Test void logoIsBundledAndRepeatedRenderDoesNotDependOnUploads() throws Exception {
  var logo=new org.springframework.core.io.ClassPathResource(EmailTemplate.LOGO_RESOURCE);
  assertTrue(logo.exists());try(var stream=logo.getInputStream()){var image=javax.imageio.ImageIO.read(stream);assertEquals(1024,image.getWidth());assertEquals(240,image.getHeight());}
  assertTrue(EmailTemplate.render("Account update","<p>Hello</p>").contains("cid:"+EmailTemplate.LOGO_CID));
 }
 @Test void plainMessagesEscapeNamesAndReasonsAndPreserveSignedLinks(){
  var text=new SimpleMailMessage();text.setFrom("team@example.com");text.setTo("member@example.com");text.setSubject("Vouch appeal required");text.setText("Hello <img src=x onerror=alert(1)>,\n\nhttps://example.com/appeal?token=secret&next=review\n\nPlease keep this link private.");
  BrandedEmail.sendText(mail,text);var m=sent();String html=EmailTestContent.html(m);assertTrue(EmailTestContent.plain(m).startsWith(text.getText()));assertTrue(EmailTestContent.plain(m).contains(EmailAudience.GENERAL.slogan()));assertEquals(1,EmailTestContent.logoCount(m));assertTrue(html.contains("&lt;img"));assertFalse(html.contains("<img src=x"));assertTrue(html.contains("token=secret&amp;next=review"));assertTrue(html.contains("Open vouch appeal</a>"));
 }
 @Test void verificationHasSelectableCodeCopyPageFragmentConfiguredExpiryAndNoEmailScripts(){
  BrandedEmail.sendVerification(mail,"team@example.com","member@example.com","012345",Duration.ofMinutes(7),"https://api.example.com/old?unused=1#old");
  var m=sent();String html=EmailTestContent.html(m);assertTrue(html.contains("012345"));assertTrue(html.contains("https://api.example.com/email/copy-code#012345"));assertTrue(html.contains("7 minutes"));assertTrue(html.contains("Copy code</a>"));assertTrue(html.contains("opens a page"));assertFalse(html.contains("<script"));assertFalse(html.contains("onclick="));assertFalse(html.contains("?code="));assertEquals(1,EmailTestContent.logoCount(m));
 }
 @Test void htmlAlternativesRetainActionLinksAndAvoidNestedDocuments() throws Exception {
  var m=mail.createMimeMessage();var helper=new BrandedMimeMessageHelper(m,true,"UTF-8");helper.setSubject("Review update");helper.setText("<!doctype html><html><head><title>Old</title></head><body><h2>Review approved</h2><a href=\"https://example.com/review?token=secret&amp;review=true\">View review</a></body></html>",true);
  assertEquals(1,EmailTestContent.logoCount(m));String plain=EmailTestContent.plain(m),html=EmailTestContent.html(m);assertTrue(plain.contains("https://example.com/review?token=secret&review=true"));assertEquals(1,html.split("<!doctype html>",-1).length-1);assertFalse(html.contains("<title>Old</title>"));
 }
 @Test void existingReviewAndVouchSendersUseSharedLogoAndKeepWorkflowLinks(){
  User buyer=user("Buyer"),lister=user("Lister");Listing listing=new Listing();listing.setListingTitle("Home cooking");
  new ReviewRequestEmailSender(mail,"team@example.com",true).send(buyer,lister,listing,"https://example.com/service?review=true&token=private");
  var request=new VouchRequestEntity();request.setId(UUID.randomUUID());request.setMessage("Please vouch for me.");
  var props=new AppProperties(null,null,null,new AppProperties.Mail(true,"team@example.com"),null,new AppProperties.Vouch("https://example.com/signup",null,"https://api.example.com",null));
  new VouchRequestEmailSender(mail,props).send(lister,buyer,request,"private-token");
  new VouchSuccessEmailSender(mail,props).send(lister,buyer,3);
  var c=ArgumentCaptor.forClass(MimeMessage.class);verify(mail,times(3)).send(c.capture());for(var m:c.getAllValues()){assertEquals(1,EmailTestContent.logoCount(m));assertFalse(EmailTestContent.plain(m).isBlank());}
  assertTrue(EmailTestContent.html(c.getAllValues().get(0)).contains("review=true&amp;token=private"));
  assertTrue(EmailTestContent.plain(c.getAllValues().get(1)).contains("action=accept"));assertTrue(EmailTestContent.plain(c.getAllValues().get(1)).contains("action=decline"));
 }
 private User user(String first){var u=new User();u.setId(UUID.randomUUID());u.setFirstName(first);u.setLastName("Member");u.setEmail(first.toLowerCase()+"@example.com");return u;}
}
