package com.drukconnect.drukconnect.common;

import java.util.Set;
import org.springframework.http.HttpStatus;

public final class AustralianStates {
  public static final Set<String> CODES =
      Set.of("ACT", "NSW", "NT", "QLD", "SA", "TAS", "VIC", "WA");

  private AustralianStates() {}

  public static String require(String value) {
    if (value == null || !CODES.contains(value))
      throw new ApiException(
          HttpStatus.BAD_REQUEST, "INVALID_STATE", "Choose an Australian state or territory.");
    return value;
  }
}
