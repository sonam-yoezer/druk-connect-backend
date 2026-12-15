package com.drukconnect.drukconnect.dto.profile;

import jakarta.validation.constraints.*;

public record UpdateProfileRequest(
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @Size(max = 1000) String bio,
        @Size(max = 180) String location,
        @Pattern(regexp="ACT|NSW|NT|QLD|SA|TAS|VIC|WA|OUTSIDE",message="Choose an Australian state or territory, or Outside Australia") String state) {
 public UpdateProfileRequest(String firstName,String lastName,String bio,String location) {this(firstName,lastName,bio,location,null);}
}
