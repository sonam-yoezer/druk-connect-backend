package com.drukconnect.drukconnect.dto.feedback;
import com.drukconnect.drukconnect.enums.feedback.FeedbackStatus;
import jakarta.validation.constraints.*;
public record UpdateFeedbackStatusRequest(@NotNull FeedbackStatus status,@NotBlank @Size(max=2000) String reason) {}
