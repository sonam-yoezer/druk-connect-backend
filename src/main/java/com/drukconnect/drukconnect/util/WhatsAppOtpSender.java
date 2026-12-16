package com.drukconnect.drukconnect.util;

import com.drukconnect.drukconnect.config.AppProperties;
import com.drukconnect.drukconnect.config.WhatsAppProperties;
import com.drukconnect.drukconnect.enums.authentication.OtpChannel;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;

/**
 * Sends the phone verification code as a WhatsApp message through WasenderAPI
 * (POST {api-url}/api/send-message). Based on the WhatsApp OTP prototype by Tshering Wangdi.
 *
 * WasenderAPI sends from a linked WhatsApp number (unofficial API): use a number kept only for
 * the site. The code itself is never logged, except in log-only mode for local testing.
 */
@Component
@ConditionalOnProperty(prefix = "app.whatsapp", name = "enabled", havingValue = "true")
public class WhatsAppOtpSender implements OtpSender {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppOtpSender.class);

    private final RestClient http;
    private final boolean logOnly;
    private final long ttlMinutes;

    public WhatsAppOtpSender(RestClient.Builder builder, WhatsAppProperties whatsApp, AppProperties properties) {
        this.logOnly = whatsApp.logOnly();
        this.ttlMinutes = Math.max(1, properties.otp().ttl().toMinutes());

        if (!logOnly && (whatsApp.apiKey() == null || whatsApp.apiKey().isBlank())) {
            throw new IllegalStateException(
                    "app.whatsapp.api-key is empty: set WASENDER_API_KEY / APP_WHATSAPP_API_KEY, or set app.whatsapp.log-only=true");
        }

        this.http = builder
                .baseUrl(whatsApp.apiUrl())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + whatsApp.apiKey())
                .build();
    }

    @Override
    public OtpChannel channel() {
        return OtpChannel.PHONE;
    }

    /** @param destination E.164 number, e.g. +61412345678 */
    @Override
    public void send(String destination, String otp) {
        if (logOnly) {
            log.warn("[WHATSAPP LOG-ONLY] verification code for {} is {}", mask(destination), otp);
            return;
        }

        String text = otp + " is your Bhutanese Marketplace verification code. It expires in "
                + ttlMinutes + " minutes. Do not share this code with anyone.";

        WasenderResponse response;
        try {
            response = http.post()
                    .uri("/api/send-message")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("to", destination, "text", text))
                    .retrieve()
                    .body(WasenderResponse.class);
        } catch (RestClientResponseException ex) {
            // WasenderAPI's reason helps debugging (401 = wrong key, 422 = not on WhatsApp). The code is never logged.
            log.warn("WhatsApp code to {} failed: HTTP {} {}",
                    mask(destination), ex.getStatusCode().value(), ex.getResponseBodyAsString());
            throw new IllegalStateException("WhatsApp delivery failed (HTTP " + ex.getStatusCode().value() + ")");
        }

        // Some WasenderAPI errors come back as HTTP 200 with success=false.
        if (response != null && Boolean.FALSE.equals(response.success())) {
            String reason = response.message() == null ? "unknown error" : response.message();
            log.warn("WhatsApp code to {} rejected: {}", mask(destination), reason);
            throw new IllegalStateException("WhatsApp delivery rejected: " + reason);
        }

        log.info("WhatsApp verification code sent to {}", mask(destination));
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record WasenderResponse(Boolean success, String message) {}

    private static String mask(String phone) {
        if (phone == null || phone.length() <= 7) return "****";
        return phone.substring(0, 4) + "•••" + phone.substring(phone.length() - 3);
    }
}
