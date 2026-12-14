package com.drukconnect.drukconnect.util;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.MimeMessageHelper;

/** Central composition boundary used by every outbound email sender. */
public final class BrandedMimeMessageHelper extends MimeMessageHelper {
  private final EmailAudience audience;
  public BrandedMimeMessageHelper(MimeMessage message, boolean multipart, String encoding) throws MessagingException {
    this(message, multipart, encoding, EmailAudience.GENERAL);
  }
  public BrandedMimeMessageHelper(MimeMessage message, boolean multipart, String encoding, EmailAudience audience) throws MessagingException {
    super(message, MimeMessageHelper.MULTIPART_MODE_RELATED, encoding);
    this.audience = audience;
  }
  @Override public void setText(String text, boolean html) throws MessagingException {
    String body = html ? text : EmailTemplate.fromText(getMimeMessage().getSubject(), text);
    setBrandedText(html ? EmailTemplate.plainText(text) : text, body);
  }
  @Override public void setText(String text) throws MessagingException { setText(text,false); }
  @Override public void setText(String plainText, String htmlText) throws MessagingException {
    setBrandedText(plainText, htmlText);
  }
  private void setBrandedText(String plainText, String html) throws MessagingException {
    super.setText(plainText + "\n\nBhutanese Marketplace\n" + audience.slogan(), EmailTemplate.render(getMimeMessage().getSubject(), html, audience));
    addInline(EmailTemplate.LOGO_CID, new ClassPathResource(EmailTemplate.LOGO_RESOURCE), "image/png");
  }
}
