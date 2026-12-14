package com.drukconnect.drukconnect.util;

import java.net.URI;
import java.util.regex.Pattern;
import org.springframework.web.util.HtmlUtils;

/** Email-safe table layout; no scripts, remote fonts, or externally hosted logo. */
public final class EmailTemplate {
  public static final String LOGO_RESOURCE = "mail/bhutanese-marketplace-logo.png";
  public static final String LOGO_CID = "bhutanese-marketplace-logo";
  private static final Pattern URL = Pattern.compile("https?://[^\\s<>]+", Pattern.CASE_INSENSITIVE);
  private EmailTemplate() {}

  public static String escape(String value) { return HtmlUtils.htmlEscape(value == null ? "" : value); }

  public static String render(String subject, String html) {
    return render(subject, html, EmailAudience.GENERAL);
  }
  public static String render(String subject, String html, EmailAudience audience) {
    var matcher = Pattern.compile("(?is)<body\\b[^>]*>(.*?)</body>").matcher(html);
    String content = matcher.find() ? matcher.group(1) : html;
    return """
        <!doctype html><html lang="en"><head><meta charset="UTF-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <meta name="color-scheme" content="light"><title>%s</title>
        <style>body,table,td{font-family:Arial,Helvetica,sans-serif}a{color:#07877e}
        .email-content{font-size:15px;line-height:1.7;color:#243431}
        .email-content h1,.email-content h2,.email-content h3{color:#142c28;line-height:1.35}
        .email-content p{margin:0 0 18px}.email-content a{overflow-wrap:anywhere}
        @media only screen and (max-width:600px){.email-padding{padding:24px 18px!important}.email-shell{width:100%%!important}}
        </style></head><body style="margin:0;padding:0;background-color:#f2f6f5;color:#243431">
        <div style="display:none;max-height:0;overflow:hidden;opacity:0">%s</div>
        <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="background-color:#f2f6f5">
        <tr><td align="center" style="padding:28px 12px">
        <table role="presentation" class="email-shell" width="600" cellpadding="0" cellspacing="0" style="width:100%%;max-width:600px;background-color:#ffffff;border:1px solid #dfe9e6;border-top:5px solid #07877e;border-radius:12px">
        <tr><td align="center" style="padding:30px 24px 26px;border-bottom:1px solid #e8efed">
        <img src="cid:%s" width="340" height="80" alt="Bhutanese Marketplace" style="display:block;width:340px;max-width:100%%;height:auto;border:0">
        </td></tr><tr><td class="email-padding email-content" style="padding:30px 32px;font-family:Arial,Helvetica,sans-serif;font-size:15px;line-height:1.7;color:#243431">%s</td></tr>
        <tr><td align="center" style="padding:22px 26px;background-color:#f8fbfa;border-top:1px solid #e8efed;font-size:12px;line-height:1.6;color:#647671">
        <strong style="color:#243431">Bhutanese Marketplace</strong><br>%s<br>This is an automated account notification. Please do not share verification codes or private links.
        </td></tr></table></td></tr></table></body></html>
        """.formatted(escape(subject), escape(subject), LOGO_CID, content, escape(audience.slogan()));
  }

  /** Render plain messages without interpreting member-supplied names or reasons as HTML. */
  public static String fromText(String subject, String text) {
    StringBuilder html = new StringBuilder("<h2 style=\"margin:0 0 22px;font-size:24px\">")
        .append(escape(subject)).append("</h2>");
    for (String paragraph : text.replace("\r\n", "\n").split("\\n\\s*\\n")) {
      if (paragraph.isBlank()) continue;
      String value = paragraph.strip();
      if (value.equals("Bhutanese Marketplace")) continue;
      if (URL.matcher(value).matches()) {
        html.append(button(actionLabel(subject, value), value));
      } else {
        var match = URL.matcher(value); int last = 0;
        html.append("<p style=\"margin:0 0 18px\">");
        while (match.find()) {
          html.append(escape(value.substring(last, match.start())).replace("\n", "<br>"));
          html.append("<a style=\"color:#07877e;text-decoration:underline;word-break:break-word\" href=\"")
              .append(escape(match.group())).append("\">").append(escape(match.group())).append("</a>");
          last = match.end();
        }
        html.append(escape(value.substring(last)).replace("\n", "<br>")).append("</p>");
      }
    }
    return html.toString();
  }

  private static String actionLabel(String subject, String url) {
    if (url.contains("/sign-in") || url.contains("/auth/login")) return "Sign in to Bhutanese Marketplace";
    String lower = subject.toLowerCase(java.util.Locale.ROOT);
    if (lower.contains("password")) return "Reset password";
    if (lower.contains("appeal")) return "Open vouch appeal";
    if (lower.contains("invitation")) return "Create an account to vouch";
    return "Continue to Bhutanese Marketplace";
  }

  public static String button(String label, String url) {
    URI uri = URI.create(url);
    if (!"https".equalsIgnoreCase(uri.getScheme()) && !"http".equalsIgnoreCase(uri.getScheme()))
      throw new IllegalArgumentException("Email action URLs must use HTTP or HTTPS");
    return "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:22px 0\"><tr><td bgcolor=\"#07877e\" style=\"border-radius:6px;background-color:#07877e\"><a href=\""
        + escape(url) + "\" target=\"_blank\" rel=\"noopener noreferrer\" style=\"display:inline-block;padding:13px 24px;color:#ffffff;font-family:Arial,Helvetica,sans-serif;font-size:15px;font-weight:bold;text-decoration:none;border:1px solid #07877e;border-radius:6px\">"
        + escape(label) + "</a></td></tr></table>";
  }

  /** Preserve action destinations in the text alternative, including signed query strings. */
  public static String plainText(String html) {
    String body = html.replaceAll("(?is)<(head|script|style)\\b[^>]*>.*?</\\1\\s*>", "");
    var links = Pattern.compile("(?is)<a\\b[^>]*href\\s*=\\s*[\"']([^\"']*)[\"'][^>]*>(.*?)</a\\s*>").matcher(body);
    body = links.replaceAll(match -> java.util.regex.Matcher.quoteReplacement(match.group(2) + " (" + match.group(1) + ")"));
    body = body.replaceAll("(?i)<br\\s*/?>|</(?:p|div|tr|h[1-6]|li)\\s*>", "\n")
        .replaceAll("(?i)<li\\b[^>]*>", "\n• ").replaceAll("<[^>]*>", "");
    return HtmlUtils.htmlUnescape(body).replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n{3,}","\n\n").strip();
  }
}
