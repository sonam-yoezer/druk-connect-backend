package com.drukconnect.drukconnect.util;

import com.drukconnect.drukconnect.config.AppProperties;
import com.drukconnect.drukconnect.enums.authentication.OtpChannel;

import lombok.extern.slf4j.Slf4j;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;


@Slf4j
@Component
@ConditionalOnProperty(
        prefix = "app.mail",
        name = "enabled",
        havingValue = "true"
)
public class SmtpEmailOtpSender
        implements OtpSender {


    private final JavaMailSender mailSender;

    private final AppProperties properties;
    private final com.drukconnect.drukconnect.repository.authentication.UserRepository users;


    public SmtpEmailOtpSender(JavaMailSender mailSender, AppProperties properties) {
        this(mailSender, properties, null);
    }
    @org.springframework.beans.factory.annotation.Autowired
    public SmtpEmailOtpSender(JavaMailSender mailSender, AppProperties properties,
            com.drukconnect.drukconnect.repository.authentication.UserRepository users) {
        this.mailSender = mailSender; this.properties = properties; this.users = users;
    }

    /*
     * =========================================================
     * CHANNEL
     * =========================================================
     */
    @Override
    public OtpChannel channel() {

        return OtpChannel.EMAIL;
    }


    /*
     * =========================================================
     * SEND EMAIL OTP
     * =========================================================
     */
    @Override
    public void send(
            String email,
            String otp
    ) {

        log.info(
                "Sending email OTP to [{}]",
                email
        );


        BrandedEmail.sendVerification(mailSender, properties.mail().from(), email, otp,
                properties.otp().ttl(), properties.vouch().backendUrl(),
                users == null ? EmailAudience.GENERAL : users.findByEmailIgnoreCase(email).map(EmailAudience::forUser).orElse(EmailAudience.GENERAL));

        log.info(
                "Email OTP successfully submitted to SMTP for [{}]",
                email
        );
    }
}