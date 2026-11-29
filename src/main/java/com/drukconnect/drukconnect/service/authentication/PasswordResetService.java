package com.drukconnect.drukconnect.service.authentication;

import com.drukconnect.drukconnect.common.*;
import com.drukconnect.drukconnect.dto.authentication.*;
import com.drukconnect.drukconnect.entity.authentication.PasswordResetToken;
import com.drukconnect.drukconnect.enums.authentication.UserStatus;
import com.drukconnect.drukconnect.repository.authentication.*;
import com.drukconnect.drukconnect.util.PasswordResetEmailSender;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;

@Service
public class PasswordResetService {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(PasswordResetService.class);
    private static final String REQUEST_MESSAGE = "If an eligible account exists for this email, a password reset link will be sent. Please check your inbox and spam folder.";
    private final UserRepository users;
    private final PasswordResetTokenRepository resets;
    private final AuthSessionRepository sessions;
    private final PasswordEncoder passwords;
    private final PasswordResetEmailSender email;
    private final AuditService audit;
    private final SecureRandom random = new SecureRandom();
    public PasswordResetService(UserRepository users, PasswordResetTokenRepository resets, AuthSessionRepository sessions,
            PasswordEncoder passwords, PasswordResetEmailSender email, AuditService audit) {
        this.users=users; this.resets=resets; this.sessions=sessions; this.passwords=passwords; this.email=email; this.audit=audit;
    }
    @Transactional
    public MessageResponse request(ForgotPasswordRequest request, RequestMetadata meta) {
        var found = users.findByEmailIgnoreCase(request.email().trim().toLowerCase(Locale.ROOT));
        if (found.isEmpty()) return new MessageResponse(REQUEST_MESSAGE);
        var user = users.findForProfileUpdate(found.get().getId()).orElseThrow();
        if (user.getStatus() != UserStatus.ACTIVE) return new MessageResponse(REQUEST_MESSAGE);
        var existing = resets.findByUserId(user.getId());
        Instant now = Instant.now();
        if (existing.isPresent() && existing.get().getRequestedAt().plusSeconds(60).isAfter(now))
            return new MessageResponse(REQUEST_MESSAGE);
        byte[] bytes = new byte[32]; random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        // Send before mutating a managed challenge so a delivery failure preserves any old valid link.
        try { email.send(user.getEmail(), token); }
        catch (RuntimeException exception) {
            log.warn("Password reset email delivery failed for userId={}", user.getId());
            return new MessageResponse(REQUEST_MESSAGE);
        }
        PasswordResetToken reset = existing.orElseGet(PasswordResetToken::new);
        reset.setUser(user); reset.setEmailSnapshot(user.getEmail()); reset.setTokenHash(hash(token));
        reset.setRequestedAt(now); reset.setExpiresAt(now.plusSeconds(15*60)); reset.setConsumedAt(null);
        resets.saveAndFlush(reset);
        audit.log("PASSWORD_RESET_LINK_SENT", user.getId(), null, null, null, meta, null);
        return new MessageResponse(REQUEST_MESSAGE);
    }
    @Transactional
    public MessageResponse reset(ResetPasswordRequest request, RequestMetadata meta) {
        if (request.newPassword().getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_PASSWORD","Password must be at most 72 UTF-8 bytes");
        String tokenHash = hash(request.token());
        UUID userId = resets.findUserIdByTokenHash(tokenHash).orElseThrow(this::invalid);
        // Both request and reset lock the user first; the challenge is loaded fresh after this lock.
        var user = users.findForProfileUpdate(userId).orElseThrow(this::invalid);
        var reset = resets.findByTokenHash(tokenHash).orElseThrow(this::invalid);
        Instant now = Instant.now();
        if (reset.getConsumedAt()!=null || !reset.getExpiresAt().isAfter(now)
                || user.getStatus()!=UserStatus.ACTIVE || !reset.getEmailSnapshot().equalsIgnoreCase(user.getEmail())) throw invalid();
        user.setPasswordHash(passwords.encode(request.newPassword())); user.setFailedLoginAttempts(0);
        reset.setConsumedAt(now); users.saveAndFlush(user); resets.saveAndFlush(reset);
        sessions.revokeAfterPasswordReset(userId,now);
        audit.log("PASSWORD_RESET_COMPLETED",userId,null,null,null,meta,null);
        return new MessageResponse("Password reset successfully. Sign in with your new password.");
    }
    private ApiException invalid() { return new ApiException(HttpStatus.BAD_REQUEST,"INVALID_RESET_LINK",
            "This password reset link is invalid or expired. Request a new link."); }
    private String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException exception) { throw new IllegalStateException(exception); }
    }
}
