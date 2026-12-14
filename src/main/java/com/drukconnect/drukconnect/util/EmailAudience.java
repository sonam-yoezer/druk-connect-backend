package com.drukconnect.drukconnect.util;
import com.drukconnect.drukconnect.entity.authentication.User;
import com.drukconnect.drukconnect.enums.authentication.AccessTypeEnum;
public enum EmailAudience {
 GENERAL("All our services. One trusted place."),
 LISTER("Get vouched. Get trusted. Get known.");
 private final String slogan;
 EmailAudience(String slogan) { this.slogan = slogan; }
 public String slogan() { return slogan; }
 public static EmailAudience forUser(User user) {
  return user != null && user.getAccessType() == AccessTypeEnum.LISTER ? LISTER : GENERAL;
 }
}
