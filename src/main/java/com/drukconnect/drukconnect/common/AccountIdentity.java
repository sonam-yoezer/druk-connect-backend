package com.drukconnect.drukconnect.common;

import com.drukconnect.drukconnect.entity.authentication.User;
import org.springframework.http.HttpStatus;

public final class AccountIdentity {
  private AccountIdentity() {}

  public static boolean samePerson(User first, User second) {
    return first.getId().equals(second.getId()) || first.getPhoneNumber()!=null && first.getPhoneNumber().equals(second.getPhoneNumber());
  }
  public static void assertDifferentForVouch(User first, User second) {
    if (samePerson(first, second)) throw new ApiException(HttpStatus.BAD_REQUEST,"SELF_VOUCH_NOT_ALLOWED","You cannot vouch for, or request a vouch from, another account using your own mobile number.");
  }
}
