package com.drukconnect.drukconnect.dto.authentication;

import com.drukconnect.drukconnect.enums.authentication.AccessTypeEnum;
import jakarta.validation.constraints.*;

public record SignupRequest(
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @NotBlank @Email @Size(max = 254) String email,
        // Optional for BUYER accounts, mandatory for LISTER accounts (enforced in AuthService.signup).
        @Size(max = 20) String phoneNumber,
        @NotBlank @Size(min = 10, max = 72) String password,
        @NotNull
        AccessTypeEnum accessType,
        @AssertTrue(message = "Community guidelines must be accepted") boolean communityGuidelinesAccepted,

        String vouchInvitationToken,
        @NotBlank @Pattern(regexp="ACT|NSW|NT|QLD|SA|TAS|VIC|WA|OUTSIDE",message="Choose an Australian state or territory, or Outside Australia") String state
) {}
