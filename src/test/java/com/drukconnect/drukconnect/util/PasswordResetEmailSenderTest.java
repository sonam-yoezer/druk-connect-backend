package com.drukconnect.drukconnect.util;

import jakarta.mail.internet.InternetAddress;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.Session;
import java.util.Properties;
import org.springframework.mail.javamail.JavaMailSender;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PasswordResetEmailSenderTest {
    @Test void emailContainsBrandedSingleUseLinkOnConfiguredFrontend() throws Exception {
        var mail=mock(JavaMailSender.class);
        when(mail.createMimeMessage()).thenAnswer(i -> new MimeMessage(Session.getInstance(new Properties())));
        new PasswordResetEmailSender(mail,"sender@example.com","https://www.bhutanesemarketplace.au/",true)
            .send("recipient@example.com","a".repeat(43));
        var capture=ArgumentCaptor.forClass(MimeMessage.class); verify(mail).send(capture.capture());
        var message=capture.getValue();
        assertEquals("Bhutanese Marketplace",((InternetAddress) message.getFrom()[0]).getPersonal());
        assertEquals("recipient@example.com",((InternetAddress)message.getAllRecipients()[0]).getAddress());
        assertTrue(EmailTestContent.plain(message).contains("https://www.bhutanesemarketplace.au/reset?token="+"a".repeat(43)));
        assertTrue(EmailTestContent.plain(message).contains("expires in 15 minutes"));
        assertFalse(EmailTestContent.plain(message).contains("localhost"));
        assertEquals(1,EmailTestContent.logoCount(message));
        assertTrue(EmailTestContent.html(message).contains("Reset password</a>"));
    }
}
