package com.drukconnect.drukconnect.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * app.whatsapp.* : sends phone verification codes on WhatsApp through WasenderAPI.
 *
 * enabled  - turn the WhatsApp sender on (turn app.sms.enabled off, so only one phone sender runs)
 * api-url  - WasenderAPI base URL, default https://wasenderapi.com
 * api-key  - the WasenderAPI session key; set it as an environment variable, never commit it
 * log-only - local testing: write the code to the log instead of sending it
 */
@ConfigurationProperties(prefix = "app.whatsapp")
public record WhatsAppProperties(
        boolean enabled,
        String apiUrl,
        String apiKey,
        boolean logOnly
) {
    public WhatsAppProperties {
        if (apiUrl == null || apiUrl.isBlank()) apiUrl = "https://wasenderapi.com";
    }
}
