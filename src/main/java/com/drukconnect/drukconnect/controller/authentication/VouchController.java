package com.drukconnect.drukconnect.controller.authentication;

import com.drukconnect.drukconnect.common.RequestMetadata;
import com.drukconnect.drukconnect.common.ApiException;
import com.drukconnect.drukconnect.dto.authentication.*;
import com.drukconnect.drukconnect.service.authentication.VouchService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/vouch-requests")
public class VouchController {

    private final VouchService vouchService;

    public VouchController(
            VouchService vouchService
    ) {
        this.vouchService =
                vouchService;
    }

    /*
     * =========================================================
     * SEARCH BUYERS
     *
     * LISTER does not need login token.
     * LISTER userId is supplied in path.
     *
     * Search using:
     * - email
     * - first name
     * - last name
     * - full name
     * =========================================================
     */
    @GetMapping("/users/{requesterUserId}/search")
    public List<VouchUserSearchResponse> searchUsers(
            @PathVariable UUID requesterUserId,
            @RequestParam String query
    ) {

        return vouchService.searchUsers(
                requesterUserId,
                query
        );
    }

    /*
     * =========================================================
     * CREATE NORMAL VOUCH REQUEST
     *
     * LISTER -> Existing BUYER
     * =========================================================
     */
    @PostMapping("/users/{requesterUserId}/requests")
    @ResponseStatus(HttpStatus.CREATED)
    public VouchRequestResponse create(
            @PathVariable UUID requesterUserId,
            @Valid
            @RequestBody
            CreateVouchRequest request,
            HttpServletRequest httpRequest
    ) {

        return vouchService.create(
                requesterUserId,
                request,
                RequestMetadata.from(
                        httpRequest
                )
        );
    }

    /*
     * =========================================================
     * BUYER RESPONDS TO VOUCH REQUEST
     *
     * currentUserId = BUYER user id
     * =========================================================
     */
    @PostMapping(
            "/users/{currentUserId}/requests/{requestId}/respond"
    )
    public VouchRequestResponse respond(
            @PathVariable UUID currentUserId,
            @PathVariable UUID requestId,
            @Valid
            @RequestBody
            RespondVouchRequest request,
            HttpServletRequest httpRequest
    ) {

        return vouchService.respond(
                currentUserId,
                requestId,
                request,
                RequestMetadata.from(
                        httpRequest
                )
        );
    }

    /*
     * =========================================================
     * INVITE NON-REGISTERED USER THROUGH EMAIL
     *
     * LISTER user id supplied in path.
     * =========================================================
     */
    @PostMapping(
            "/users/{requesterUserId}/invitations"
    )
    @ResponseStatus(HttpStatus.CREATED)
    public VouchInvitationResponse inviteByEmail(
            @PathVariable UUID requesterUserId,
            @Valid
            @RequestBody
            CreateVouchInvitationRequest request,
            HttpServletRequest httpRequest
    ) {

        return vouchService.inviteByEmail(
                requesterUserId,
                request,
                RequestMetadata.from(
                        httpRequest
                )
        );
    }

    @GetMapping("/me/incoming")
    public List<IncomingVouchRequestResponse> getReceivedVouchRequests(
            @AuthenticationPrincipal Jwt jwt
    ) {

        UUID userId =
                UUID.fromString(
                        jwt.getSubject()
                );

        return vouchService
                .getReceivedVouchRequests(
                        userId
                );
    }

    @RequestMapping(
            value = "/email/{requestId}/respond",
            method = {
                    RequestMethod.GET,
                    RequestMethod.POST
            }
    )
    public ResponseEntity<?> respondFromEmail(
            @PathVariable UUID requestId,
            @RequestParam(required = false) String token,
            @RequestParam(required = false) String action,
            @RequestBody(required = false) RespondVouchRequest request,
            HttpServletRequest httpRequest
    ) {

        if ("GET".equalsIgnoreCase(httpRequest.getMethod())) {
            if (!"accept".equalsIgnoreCase(action) && !"decline".equalsIgnoreCase(action)) {
                return emailAlert(HttpStatus.BAD_REQUEST, "Invalid vouch action. Please use the Accept or Decline button in your email.");
            }
            boolean accept = "accept".equalsIgnoreCase(action);
            try {
                vouchService.respondFromEmail(requestId, token, new RespondVouchRequest(accept),
                        RequestMetadata.from(httpRequest));
                return emailAlert(HttpStatus.OK, accept
                        ? "Vouch accepted successfully."
                        : "Vouch request declined successfully.");
            } catch (ApiException exception) {
                String message = switch (exception.getCode()) {
                    case "VOUCH_REQUEST_NOT_FOUND" -> "This vouch request has already been answered, or the link has expired.";
                    case "INVALID_VOUCH_TOKEN", "VOUCH_TOKEN_EXPIRED" -> "This vouch link is invalid or has expired. Please ask the lister to send a new request.";
                    default -> exception.getMessage();
                };
                return emailAlert(exception.getStatus(), message);
            }
        }

        /*
         * =========================================================
         * NORMAL API POST
         * =========================================================
         */
        if (
                request == null
        ) {

            return ResponseEntity
                    .badRequest()
                    .body(
                            "Request body is required"
                    );
        }

        VouchRequestResponse response =
                vouchService.respondFromEmail(
                        requestId,
                        token,
                        request,
                        RequestMetadata.from(
                                httpRequest
                        )
                );

        return ResponseEntity.ok(
                response
        );
    }

    /** Browser email links always return HTML, including used or expired one-time links. */
    private ResponseEntity<String> emailAlert(HttpStatus status, String message) {
        String html = """
                <!doctype html><html lang="en"><head>
                <meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1">
                <title>Vouch response — Bhutanese Marketplace</title>
                </head><body style="margin:0;padding:32px 18px;background:#f2f6f5;color:#243431;font:16px/1.6 Arial,sans-serif">
                <main style="max-width:560px;margin:10vh auto;padding:28px;background:white;border:1px solid #dfe9e6;border-top:5px solid #07877e;border-radius:12px">
                <h1 style="font-size:23px">Bhutanese Marketplace</h1>
                <p id="vouch-result" role="alert">%s</p>
                <p>You can close this page and return to your email.</p>
                </main><script>
                alert(document.getElementById('vouch-result').textContent);
                window.close();
                </script></body></html>
                """.formatted(org.springframework.web.util.HtmlUtils.htmlEscape(message));
        return ResponseEntity.status(status)
                .contentType(MediaType.parseMediaType("text/html;charset=UTF-8"))
                .cacheControl(org.springframework.http.CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer")
                .header("X-Robots-Tag", "noindex, nofollow")
                .body(html);
    }

    @GetMapping(
            "/users/{userId}/vouch-count"
    )
    public VouchCountResponse getVouchCount(
            @PathVariable UUID userId
    ) {

        return vouchService
                .getVouchCount(
                        userId
                );
    }

    /*
     * =========================================================
     * BUYER - GET PEOPLE I HAVE VOUCHED FOR
     * =========================================================
     */
    @GetMapping("/me/given-vouches")
    public BuyerVouchesResponse getMyGivenVouches(

            @AuthenticationPrincipal
            Jwt jwt

    ) {

        UUID buyerUserId =
                UUID.fromString(
                        jwt.getSubject()
                );

        return vouchService
                .getMyGivenVouches(
                        buyerUserId
                );
    }

    /*
     * =========================================================
     * BUYER - REQUEST VOUCH WITHDRAWAL
     * =========================================================
     */
    @PostMapping(
            "/vouches/{vouchId}/withdraw"
    )
    public VouchWithdrawalResponse requestWithdrawal(

            @AuthenticationPrincipal
            Jwt jwt,

            @PathVariable
            UUID vouchId,

            @Valid
            @RequestBody
            RequestVouchWithdrawalRequest request,

            HttpServletRequest httpRequest

    ) {

        UUID buyerUserId =
                UUID.fromString(
                        jwt.getSubject()
                );

        return vouchService
                .requestVouchWithdrawal(
                        buyerUserId,
                        vouchId,
                        request,
                        RequestMetadata.from(
                                httpRequest
                        )
                );
    }

    /*
     * =========================================================
     * GET PENDING WITHDRAWALS
     * =========================================================
     */
    @GetMapping("/getPendingWithdrawals")
    public PagedAdminVouchWithdrawalResponse
    getPendingWithdrawals(

            @RequestParam(
                    defaultValue = "1"
            )
            int page,

            @RequestParam(
                    defaultValue = "10"
            )
            int size

    ) {

        return vouchService
                .getPendingWithdrawalRequests(
                        page,
                        size
                );
    }


    /*
     * =========================================================
     * APPROVE / REJECT
     * =========================================================
     */
    @PostMapping(
            "/{withdrawalRequestId}/moderate"
    )
    public VouchWithdrawalModerationResponse
    moderateWithdrawal(

            @AuthenticationPrincipal
            Jwt jwt,

            @PathVariable
            UUID withdrawalRequestId,

            @Valid
            @RequestBody
            ModerateVouchWithdrawalRequest request,

            HttpServletRequest httpRequest

    ) {

        UUID adminUserId =
                UUID.fromString(
                        jwt.getSubject()
                );

        return vouchService
                .moderateWithdrawal(
                        adminUserId,
                        withdrawalRequestId,
                        request,
                        RequestMetadata.from(
                                httpRequest
                        )
                );
    }
}