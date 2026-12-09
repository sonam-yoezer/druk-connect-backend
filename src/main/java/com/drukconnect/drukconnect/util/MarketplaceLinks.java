package com.drukconnect.drukconnect.util;

import org.springframework.web.util.UriComponentsBuilder;

public final class MarketplaceLinks {
    private MarketplaceLinks() {}
    public static String signInForVouches(String invitationUrl) {
        return UriComponentsBuilder.fromUriString(invitationUrl).replacePath("/sign-in")
                .replaceQuery(null).fragment(null).queryParam("next", "/me/requests")
                .build().encode().toUriString();
    }
}
