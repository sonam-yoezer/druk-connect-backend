package com.drukconnect.drukconnect.entity.authentication;

import com.drukconnect.drukconnect.enums.authentication.AccessTypeEnum;
import com.drukconnect.drukconnect.enums.authentication.UserStatus;
import jakarta.persistence.*;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Entity
@Data
@Table(name = "users", uniqueConstraints = @UniqueConstraint(name="uk_users_phone_access_type",columnNames={"phone_number","access_type"}))
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(name = "phone_number", nullable = false, length = 20)
    private String phoneNumber;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private UserStatus status;

    @Column(name = "phone_verified_at")
    private Instant phoneVerifiedAt;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Column(name = "failed_login_attempts", nullable = false)
    private int failedLoginAttempts;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "access_type",
            nullable = false,
            length = 20
    )
    private AccessTypeEnum accessType;

    @Column(name = "show_email", nullable = false)
    private boolean showEmail = true;

    @Column(name = "show_phone_number", nullable = false)
    private boolean showPhoneNumber = true;

    @Transient
    public String getPublicEmail() { return showEmail ? email : null; }

    @Transient
    public String getPublicPhoneNumber() { return showPhoneNumber ? phoneNumber : null; }

    @Column(name = "state", length = 3)
    private String state;

    @Column(name = "bio", length = 1000)
    private String bio;

    @Column(name = "location", length = 180)
    private String location;

    @Column(name = "profile_image_path", length = 500)
    private String profileImagePath;

    @Transient
    public String getProfileImageUrl() {
        if (profileImagePath == null) return null;
        String version = profileImagePath.substring(profileImagePath.lastIndexOf('/') + 1);
        return "/api/v1/users/" + id + "/profile-image?v=" + version;
    }

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();

        if (createdAt == null) {
            createdAt = now;
        }

        updatedAt = now;

        if (status == null) {
            status = UserStatus.PENDING_VERIFICATION;
        }
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

}