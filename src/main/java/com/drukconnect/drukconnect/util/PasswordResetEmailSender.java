package com.drukconnect.drukconnect.util;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class PasswordResetEmailSender {
    private final JavaMailSender mail;
    private final String from;
    private final String frontendUrl;
    private final boolean enabled;
    private final com.drukconnect.drukconnect.repository.authentication.UserRepository users;
    public PasswordResetEmailSender(JavaMailSender mail, String from, String frontendUrl, boolean enabled) {
        this(mail, from, frontendUrl, enabled, null);
    }
    @org.springframework.beans.factory.annotation.Autowired
    public PasswordResetEmailSender(JavaMailSender mail, @Value("${app.mail.from}") String from,
            @Value("${app.frontend-url:http://localhost:3000}") String frontendUrl,
            @Value("${app.mail.enabled:true}") boolean enabled,
            com.drukconnect.drukconnect.repository.authentication.UserRepository users) {
        this.mail = mail; this.from = from; this.frontendUrl = frontendUrl; this.enabled = enabled; this.users = users;
    }
    public void send(String email, String token) {
        if (!enabled) throw new IllegalStateException("Password reset email delivery is disabled");
        String link = UriComponentsBuilder.fromUriString(frontendUrl).replacePath("/reset")
                .replaceQuery(null).fragment(null).queryParam("token", token).build().encode().toUriString();
        var message = new SimpleMailMessage();
        message.setFrom(MailBranding.from(from)); message.setTo(email);
        message.setSubject("Reset your Bhutanese Marketplace password");
        message.setText("""
                Hello,

                We received a request to reset your Bhutanese Marketplace password.
                Choose a new password using this link:

                %s

                This link expires in 15 minutes and can only be used once.
                If you did not request this, ignore this email. Your password will remain unchanged.

                Bhutanese Marketplace
                """.formatted(link));
        BrandedEmail.sendText(mail, message, users == null ? EmailAudience.GENERAL : users.findByEmailIgnoreCase(email).map(EmailAudience::forUser).orElse(EmailAudience.GENERAL));
    }
}
