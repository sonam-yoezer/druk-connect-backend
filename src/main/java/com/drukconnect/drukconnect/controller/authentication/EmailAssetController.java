package com.drukconnect.drukconnect.controller.authentication;
import com.drukconnect.drukconnect.util.EmailTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
@RestController
public class EmailAssetController {
  @GetMapping(value="/email/assets/logo.png",produces=MediaType.IMAGE_PNG_VALUE)
  public ResponseEntity<Resource> logo(){return ResponseEntity.ok().cacheControl(CacheControl.noCache()).body(new ClassPathResource(EmailTemplate.LOGO_RESOURCE));}
  @GetMapping(value="/email/copy-code",produces=MediaType.TEXT_HTML_VALUE)
  public ResponseEntity<Resource> copyPage(){return ResponseEntity.ok().cacheControl(CacheControl.noStore())
      .header("Referrer-Policy","no-referrer").header("X-Robots-Tag","noindex, nofollow")
      .header("Content-Security-Policy","default-src 'none'; img-src 'self'; script-src 'self'; style-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'")
      .body(new ClassPathResource("mail/copy-code.html"));}
  @GetMapping(value="/email/copy-code.js",produces="text/javascript")
  public ResponseEntity<Resource> script(){return ResponseEntity.ok().cacheControl(CacheControl.noCache()).body(new ClassPathResource("mail/copy-code.js"));}
  @GetMapping(value="/email/copy-code.css",produces="text/css")
  public ResponseEntity<Resource> style(){return ResponseEntity.ok().cacheControl(CacheControl.noCache()).body(new ClassPathResource("mail/copy-code.css"));}
}
