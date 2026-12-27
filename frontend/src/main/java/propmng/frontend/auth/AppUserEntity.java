package propmng.frontend.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.springframework.lang.Nullable;

import java.time.Instant;
import java.util.UUID;

/**
 * Entitas pengguna sistem pada tabel app_user.
 */
@Entity
@Table(name = "app_user")
public class AppUserEntity {

    @Id
    private UUID id;

    @Column(nullable = false, length = 64)
    private String username;

    @Column(nullable = false, length = 150)
    private String email;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "failed_login_count", nullable = false)
    private int failedLoginCount;

    @Nullable
    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Nullable
    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @SuppressWarnings("NullAway")
    protected AppUserEntity() {
    }

    public UUID getId() { return id; }
    public String getUsername() { return username; }
    public String getEmail() { return email; }
    public String getFullName() { return fullName; }
    public String getPasswordHash() { return passwordHash; }
    public String getStatus() { return status; }
    public int getFailedLoginCount() { return failedLoginCount; }
    @Nullable public Instant getLockedUntil() { return lockedUntil; }
    @Nullable public Instant getLastLoginAt() { return lastLoginAt; }

    public void markLoginSuccess(Instant now) {
        this.status = "ACTIVE";
        this.failedLoginCount = 0;
        this.lockedUntil = null;
        this.lastLoginAt = now;
    }

    public void markLoginFailure(Instant now, int maxAttempts, long lockMinutes) {
        this.failedLoginCount += 1;
        if (this.failedLoginCount >= maxAttempts) {
            this.status = "LOCKED";
            this.lockedUntil = now.plusSeconds(lockMinutes * 60);
        }
    }
}
