package com.drukconnect.drukconnect.dto.advertisement;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;

public record AdvertisementRequest(
    @NotBlank @Size(max = 160) String title,
    @Size(max = 2000) String description,
    @Size(max = 60) String actionLabel,
    @Size(max = 2000) String actionUrl,
    boolean active,
    @Min(0) @Max(100000) int sortOrder,
    Instant startsAt,
    Instant endsAt,
    @Size(max = 5) List<UUID> keepImageIds,
    Long version) {}
