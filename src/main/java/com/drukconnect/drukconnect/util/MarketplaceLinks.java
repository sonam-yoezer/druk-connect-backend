package com.drukconnect.drukconnect.util;

import org.springframework.web.util.UriComponentsBuilder;

public final class MarketplaceLinks {
    private MarketplaceLinks() {}
    public static String signInForVouches(String invitationUrl) {
        return UriComponentsBuilder.fromUriString(invitationUrl).replacePath("/auth/login")
                .replaceQuery(null).fragment(null).queryParam("redirect", "/buyer-dashboard/requests")
                .build().encode().toUriString();
    }
}
