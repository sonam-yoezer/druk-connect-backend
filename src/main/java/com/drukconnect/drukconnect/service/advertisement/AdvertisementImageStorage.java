package com.drukconnect.drukconnect.service.advertisement;

import com.drukconnect.drukconnect.service.listing.ListingImageStorageService;
import java.io.IOException;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AdvertisementImageStorage {
  private final ListingImageStorageService files;

  public AdvertisementImageStorage(
      @Value("${AD_IMAGES_DIR:${app.storage.listing-images-dir:uploads/listings}/ads}")
          String directory)
      throws IOException {
    files = new ListingImageStorageService(directory);
  }

  public String store(UUID id, MultipartFile file) {
    return files.store(id, file);
  }

  public Resource load(String path) {
    return files.load(path);
  }

  public void delete(String path) {
    files.delete(path);
  }
}
