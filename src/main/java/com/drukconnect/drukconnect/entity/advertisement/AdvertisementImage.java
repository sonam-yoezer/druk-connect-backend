package com.drukconnect.drukconnect.entity.advertisement;

import jakarta.persistence.*;
import java.util.UUID;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Data
@Table(name = "advertisement_images")
public class AdvertisementImage {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(columnDefinition = "CHAR(36)")
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "advertisement_id", nullable = false)
  private Advertisement advertisement;

  @Column(name = "image_path", nullable = false, length = 500)
  private String imagePath;

  @Column(name = "content_type", nullable = false, length = 100)
  private String contentType;

  @Column(name = "sort_order", nullable = false)
  private int sortOrder;
}
