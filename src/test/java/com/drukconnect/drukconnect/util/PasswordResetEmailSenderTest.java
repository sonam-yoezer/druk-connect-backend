package com.drukconnect.drukconnect.util;

import jakarta.mail.internet.InternetAddress;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PasswordResetEmailSenderTest {
    @Test void emailContainsBrandedSingleUseLinkOnConfiguredFrontend() throws Exception {
        var mail=mock(JavaMailSender.class);
        new PasswordResetEmailSender(mail,"sender@example.com","https://www.bhutanesemarketplace.au/",true)
            .send("recipient@example.com","a".repeat(43));
        var capture=ArgumentCaptor.forClass(SimpleMailMessage.class); verify(mail).send(capture.capture());
        var message=capture.getValue();
        assertEquals("Bhutanese Marketplace",new InternetAddress(message.getFrom()).getPersonal());
        assertArrayEquals(new String[]{"recipient@example.com"},message.getTo());
        assertTrue(message.getText().contains("https://www.bhutanesemarketplace.au/auth/reset-password?token="+"a".repeat(43)));
        assertTrue(message.getText().contains("expires in 15 minutes"));
        assertFalse(message.getText().contains("localhost"));
    }
}
