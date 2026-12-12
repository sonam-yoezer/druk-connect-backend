package com.drukconnect.drukconnect.util;
import jakarta.mail.*;
import java.io.IOException;
public final class EmailTestContent {
 private EmailTestContent(){}
 public static String plain(Part part){return text(part,"text/plain");}
 public static String html(Part part){return text(part,"text/html");}
 public static String text(Part part,String type){try{if(part instanceof jakarta.mail.internet.MimeMessage m)m.saveChanges();if(part.isMimeType(type))return (String)part.getContent();if(part.isMimeType("multipart/*")){var multi=(Multipart)part.getContent();for(int i=0;i<multi.getCount();i++){String result=text(multi.getBodyPart(i),type);if(!result.isEmpty())return result;}}return "";}catch(MessagingException|IOException e){throw new AssertionError(e);}}
 public static int logoCount(Part part){try{if(part instanceof jakarta.mail.internet.MimeMessage m)m.saveChanges();if(part instanceof jakarta.mail.internet.MimeBodyPart p){String[] ids=p.getHeader("Content-ID");if(ids!=null&&java.util.Arrays.asList(ids).contains("<"+EmailTemplate.LOGO_CID+">"))return 1;}if(part.isMimeType("multipart/*")){int n=0;var m=(Multipart)part.getContent();for(int i=0;i<m.getCount();i++)n+=logoCount(m.getBodyPart(i));return n;}return 0;}catch(Exception e){throw new AssertionError(e);}}
}
