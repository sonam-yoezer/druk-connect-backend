package com.drukconnect.drukconnect.util;

import com.drukconnect.drukconnect.config.AppProperties;
import com.drukconnect.drukconnect.entity.authentication.User;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
public class VouchInvitationEmailSender {

    private final JavaMailSender mailSender;
    private final AppProperties properties;

    public VouchInvitationEmailSender(
            JavaMailSender mailSender,
            AppProperties properties
    ) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    public void send(
            User requester,
            String email,
            String token
    ) {

        String link =
                properties.vouch().invitationUrl()
                        + "?token="
                        + token;

        SimpleMailMessage mail =
                new SimpleMailMessage();

        mail.setFrom(MailBranding.from(properties.mail().from()));

        mail.setTo(email);

        mail.setSubject(
                "Bhutanese Marketplace Vouch Invitation"
        );

        mail.setText(
                requester.getFirstName()
                        + " "
                        + requester.getLastName()
                        + " has invited you to vouch for them on Bhutanese Marketplace.\n\n"
                        + "Create an account to vouch using the link below:\n\n"
                        + link
                        + "\n\nAlready have an account? Sign in to Bhutanese Marketplace:\n"
                        + MarketplaceLinks.signInForVouches(properties.vouch().invitationUrl())
                        + "\n\nThis invitation will expire automatically."
        );

        BrandedEmail.sendText(mailSender, mail);
    }
}