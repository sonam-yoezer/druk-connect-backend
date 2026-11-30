package com.drukconnect.drukconnect.service.moderation;

import com.drukconnect.drukconnect.common.ApiException;
import com.drukconnect.drukconnect.service.profile.ProfileImageStorageService;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import javax.imageio.ImageIO;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class AdminCaseExportService {
  private final AdminCaseService cases;
  private final ProfileImageStorageService profiles;
  private final com.drukconnect.drukconnect.service.listing.ListingImageStorageService
      listingImages;

  @Value("${app.backend-url:${BACKEND_URL:http://localhost:8080}}")
  private String backend;

  public AdminCaseExportService(
      AdminCaseService cases,
      ProfileImageStorageService profiles,
      com.drukconnect.drukconnect.service.listing.ListingImageStorageService listingImages) {
    this.cases = cases;
    this.profiles = profiles;
    this.listingImages = listingImages;
  }

  private static final String[] HEADERS = {
    "Reference",
    "Status",
    "Created (UTC)",
    "Reviewed (UTC)",
    "Submitted by",
    "Email",
    "Lister",
    "Reason",
    "Details",
    "Decision reason",
    "Reviewed by",
    "Service reference",
    "Service title",
    "Source report",
    "Photo URL",
    "Photo"
  };

  private String str(Object v) {
    return v == null ? "" : v.toString();
  }

  private String[] values(AdminCaseService.CaseRow r) {
    return new String[] {
      str(r.id()),
      r.status(),
      str(r.submittedAt()),
      str(r.moderatedAt()),
      str(r.person()),
      str(r.email()),
      str(r.lister()),
      str(r.reason()),
      str(r.details()),
      str(r.decisionReason()),
      str(r.moderator()),
      str(r.listingId()),
      str(r.listingTitle()),
      str(r.sourceReportId()),
      r.photoUrl() == null ? "" : backend.replaceAll("/+$", "") + r.photoUrl(),
      ""
    };
  }

  public byte[] export(
      UUID admin, String kind, String status, LocalDate from, LocalDate to, String format)
      throws IOException {
    if (!Set.of("csv", "xlsx").contains(format))
      throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FORMAT", "Choose csv or xlsx");
    var page = cases.list(admin, kind, status, from, to, 1, 10000);
    if (page.total() > 10000)
      throw new ApiException(
          HttpStatus.BAD_REQUEST,
          "EXPORT_TOO_LARGE",
          "Use a narrower date range to export up to 10,000 records at a time.");
    if (format.equals("csv")) {
      StringBuilder csv = new StringBuilder("\uFEFF");
      csv.append(csv(HEADERS));
      for (var r : page.rows()) csv.append(csv(values(r)));
      return csv.toString().getBytes(StandardCharsets.UTF_8);
    }
    try (var wb = new XSSFWorkbook();
        var out = new ByteArrayOutputStream()) {
      var sheet = wb.createSheet("Cases");
      var font = wb.createFont();
      font.setBold(true);
      font.setColor(IndexedColors.WHITE.getIndex());
      var header = wb.createCellStyle();
      header.setFont(font);
      header.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
      header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
      var wrap = wb.createCellStyle();
      wrap.setWrapText(true);
      wrap.setVerticalAlignment(VerticalAlignment.TOP);
      var top = sheet.createRow(0);
      for (int i = 0; i < HEADERS.length; i++) {
        var c = top.createCell(i);
        c.setCellValue(HEADERS[i]);
        c.setCellStyle(header);
        sheet.setColumnWidth(i, Math.min(i == 7 || i == 8 || i == 9 ? 55 : 28, 255) * 256);
      }
      var drawing = sheet.createDrawingPatriarch();
      int index = 1;
      for (var r : page.rows()) {
        var row = sheet.createRow(index);
        row.setHeightInPoints(72);
        var vals = values(r);
        for (int c = 0; c < vals.length; c++) {
          var cell = row.createCell(c);
          cell.setCellValue(vals[c].length() > 32767 ? vals[c].substring(0, 32767) : vals[c]);
          cell.setCellStyle(wrap);
        }
        byte[] photo = photo(r);
        if (photo != null) {
          int image = wb.addPicture(photo, Workbook.PICTURE_TYPE_PNG);
          var anchor = wb.getCreationHelper().createClientAnchor();
          anchor.setCol1(15);
          anchor.setCol2(16);
          anchor.setRow1(index);
          anchor.setRow2(index + 1);
          drawing.createPicture(anchor, image);
        } else if (r.photoUrl() != null)
          row.getCell(15).setCellValue("See photo URL (image unavailable)");
        index++;
      }
      sheet.createFreezePane(0, 1);
      sheet.setAutoFilter(
          new org.apache.poi.ss.util.CellRangeAddress(0, Math.max(0, index - 1), 0, 15));
      wb.write(out);
      return out.toByteArray();
    }
  }

  private byte[] photo(AdminCaseService.CaseRow r) {
    if (r.photoPath() == null) return null;
    try {
      byte[] bytes;
      if ("profile".equals(r.photoKind())) {
        try (var in = profiles.load(r.photoPath()).getInputStream()) {
          bytes = in.readNBytes(10 * 1024 * 1024 + 1);
        }
      } else if ("listing".equals(r.photoKind())) {
        try (var in = listingImages.load(r.photoPath()).getInputStream()) {
          bytes = in.readNBytes(10 * 1024 * 1024 + 1);
        }
      } else {
        Path p = Path.of(r.photoPath());
        if (Files.size(p) > 10 * 1024 * 1024) return null;
        bytes = Files.readAllBytes(p);
      }
      if (bytes.length > 10 * 1024 * 1024) return null;
      BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
      if (image == null) return null;
      double scale = Math.min(1, 160.0 / Math.max(image.getWidth(), image.getHeight()));
      BufferedImage thumb =
          new BufferedImage(
              Math.max(1, (int) (image.getWidth() * scale)),
              Math.max(1, (int) (image.getHeight() * scale)),
              BufferedImage.TYPE_INT_ARGB);
      var g = thumb.createGraphics();
      g.drawImage(image, 0, 0, thumb.getWidth(), thumb.getHeight(), null);
      g.dispose();
      var out = new ByteArrayOutputStream();
      ImageIO.write(thumb, "png", out);
      return out.toByteArray();
    } catch (Exception e) {
      return null;
    }
  }

  private String csv(String[] values) {
    return Arrays.stream(values)
            .map(
                v -> {
                  String safe = v.stripLeading();
                  if (!safe.isEmpty() && "=+-@".indexOf(safe.charAt(0)) >= 0) v = "'" + v;
                  return "\"" + v.replace("\"", "\"\"") + "\"";
                })
            .collect(java.util.stream.Collectors.joining(","))
        + "\r\n";
  }
}
