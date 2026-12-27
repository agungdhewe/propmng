package propmng.frontend.common.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.lang.Nullable;

import java.time.Instant;
import java.util.UUID;

/**
 * Entitas append-only untuk tabel audit_log.
 */
@Entity
@Immutable
@Table(name = "audit_log")
public class AuditLogEntry {

    @Id
    private UUID id;

    @Nullable
    @Column(name = "entity_id")
    private UUID entityId;

    @Nullable
    @Column(name = "actor_user_id")
    private UUID actorUserId;

    @Nullable
    @Column(name = "actor_api_client_id")
    private UUID actorApiClientId;

    @Column(name = "module_code", nullable = false, length = 50)
    private String moduleCode;

    @Column(name = "action", nullable = false, length = 60)
    private String action;

    @Nullable
    @Column(name = "ref_type", length = 60)
    private String refType;

    @Nullable
    @Column(name = "ref_id")
    private UUID refId;

    @Nullable
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "before_data", columnDefinition = "jsonb")
    private String beforeData;

    @Nullable
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "after_data", columnDefinition = "jsonb")
    private String afterData;

    @Nullable
    @Column(name = "reason")
    private String reason;

    @Nullable
    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    @Nullable
    @Column(name = "user_agent", length = 512)
    private String userAgent;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @SuppressWarnings("NullAway")
    protected AuditLogEntry() {
    }

    public AuditLogEntry(
        UUID id,
        @Nullable UUID entityId,
        @Nullable UUID actorUserId,
        @Nullable UUID actorApiClientId,
        String moduleCode,
        String action,
        @Nullable String refType,
        @Nullable UUID refId,
        @Nullable String beforeData,
        @Nullable String afterData,
        @Nullable String reason,
        @Nullable String ipAddress,
        @Nullable String userAgent,
        Instant createdAt
    ) {
        this.id = id;
        this.entityId = entityId;
        this.actorUserId = actorUserId;
        this.actorApiClientId = actorApiClientId;
        this.moduleCode = moduleCode;
        this.action = action;
        this.refType = refType;
        this.refId = refId;
        this.beforeData = beforeData;
        this.afterData = afterData;
        this.reason = reason;
        this.ipAddress = ipAddress;
        this.userAgent = userAgent;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    @Nullable public UUID getEntityId() { return entityId; }
    @Nullable public UUID getActorUserId() { return actorUserId; }
    @Nullable public UUID getActorApiClientId() { return actorApiClientId; }
    public String getModuleCode() { return moduleCode; }
    public String getAction() { return action; }
    @Nullable public String getRefType() { return refType; }
    @Nullable public UUID getRefId() { return refId; }
    @Nullable public String getBeforeData() { return beforeData; }
    @Nullable public String getAfterData() { return afterData; }
    @Nullable public String getReason() { return reason; }
    @Nullable public String getIpAddress() { return ipAddress; }
    @Nullable public String getUserAgent() { return userAgent; }
    public Instant getCreatedAt() { return createdAt; }
}
