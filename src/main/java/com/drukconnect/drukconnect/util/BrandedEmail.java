package com.drukconnect.drukconnect.util;

import java.net.URI;
import java.time.Duration;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

public final class BrandedEmail {
  private BrandedEmail() {}
  public static void sendText(JavaMailSender sender, SimpleMailMessage text) {
    sendText(sender, text, EmailAudience.GENERAL);
  }
  public static void sendText(JavaMailSender sender, SimpleMailMessage text, EmailAudience audience) {
    try {
      var message=sender.createMimeMessage();
      var helper=new BrandedMimeMessageHelper(message,true,"UTF-8",audience);
      if(text.getFrom()!=null)helper.setFrom(text.getFrom());
      if(text.getTo()!=null)helper.setTo(text.getTo());
      if(text.getCc()!=null)helper.setCc(text.getCc());
      if(text.getBcc()!=null)helper.setBcc(text.getBcc());
      if(text.getReplyTo()!=null)helper.setReplyTo(text.getReplyTo());
      helper.setSubject(text.getSubject());
      helper.setText(text.getText()==null?"":text.getText());
      sender.send(message);
    } catch(jakarta.mail.MessagingException e){throw new MailPreparationException("Unable to compose branded email",e);}
  }

  public static void sendVerification(JavaMailSender sender,String from,String destination,String code,Duration ttl,String backendUrl) {
    sendVerification(sender, from, destination, code, ttl, backendUrl, EmailAudience.GENERAL);
  }
  public static void sendVerification(JavaMailSender sender,String from,String destination,String code,Duration ttl,String backendUrl,EmailAudience audience) {
    if(code==null || !code.matches("[0-9]{4,10}"))throw new IllegalArgumentException("Invalid verification code format");
    URI origin=URI.create(backendUrl);
    if(origin.getHost()==null || (!"https".equalsIgnoreCase(origin.getScheme()) && !"http".equalsIgnoreCase(origin.getScheme())))
      throw new IllegalArgumentException("Set BACKEND_URL to the public backend origin for verification emails");
    String copyUrl=org.springframework.web.util.UriComponentsBuilder.fromUri(origin)
        .replacePath("/email/copy-code").replaceQuery(null).fragment(code).build().toUriString();
    long seconds=ttl.toSeconds();
    String expiry=seconds%60==0?(seconds/60)+" minute"+(seconds==60?"":"s"):seconds+" seconds";
    String plain=code+" is your Bhutanese Marketplace verification code.\n\nThis code expires in "+expiry+".\n\nCopy code: "+copyUrl+"\nThe button opens a page where you can copy your code. Never share this code. If you did not request it, ignore this email.";
    String html="<h1 style=\"margin:0 0 16px;font-size:26px\">Verify your email</h1><p>Use the verification code below to continue with your Bhutanese Marketplace account.</p>"
        +"<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\"><tr><td align=\"center\" style=\"padding:22px 12px;background:#eff8f5;border:1px solid #cce8e1;border-radius:8px\"><span style=\"font-family:Consolas,monospace;font-size:34px;letter-spacing:8px;font-weight:bold;color:#076e66;user-select:all\">"+code+"</span></td></tr></table>"
        +EmailTemplate.button("Copy code",copyUrl)
        +"<p style=\"font-size:13px;color:#647671\">The button opens a page where you can copy your code. You can also select and copy the code above.</p>"
        +"<p>This code expires in <strong>"+expiry+"</strong>. Never share it with anyone.</p><p>If you did not request this code, you can safely ignore this email.</p>";
    try {
      var message=sender.createMimeMessage();var helper=new BrandedMimeMessageHelper(message,true,"UTF-8",audience);
      helper.setFrom(MailBranding.from(from));helper.setTo(destination);helper.setSubject(code+" is your Bhutanese Marketplace verification code");
      helper.setText(plain,html);sender.send(message);
    }catch(jakarta.mail.MessagingException e){throw new MailPreparationException("Unable to compose verification email",e);}
  }
}
