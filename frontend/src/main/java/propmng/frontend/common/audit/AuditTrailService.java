package propmng.frontend.common.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Helper terpusat untuk mencatat jejak audit (append-only) pada operasi sensitif.
 */
@Service
public class AuditTrailService {

    private final AuditLogRepository repository;
    private final ObjectMapper objectMapper;

    public AuditTrailService(AuditLogRepository repository, ObjectMapper objectMapper) {
        this.repository = Objects.requireNonNull(repository, "repository wajib diisi");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper wajib diisi");
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public AuditLogEntry record(
        @Nullable UUID entityId,
        @Nullable UUID actorUserId,
        String moduleCode,
        String action,
        @Nullable String refType,
        @Nullable UUID refId,
        @Nullable Object beforeData,
        @Nullable Object afterData,
        @Nullable String reason,
        @Nullable HttpServletRequest request
    ) {
        Objects.requireNonNull(moduleCode, "moduleCode wajib diisi");
        Objects.requireNonNull(action, "action wajib diisi");

        String ipAddress = request != null ? extractClientIp(request) : null;
        String userAgent = request != null ? truncate(request.getHeader("User-Agent"), 512) : null;

        AuditLogEntry entry = new AuditLogEntry(
            UUID.randomUUID(),
            entityId,
            actorUserId,
            null,
            moduleCode,
            action,
            refType,
            refId,
            toJson(beforeData),
            toJson(afterData),
            reason,
            ipAddress,
            userAgent,
            Instant.now()
        );
        return repository.save(entry);
    }

    @Nullable
    private String toJson(@Nullable Object data) {
        if (data == null) {
            return null;
        }
        if (data instanceof String str) {
            return str;
        }
        try {
            return objectMapper.writeValueAsString(data);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Gagal serialisasi data audit ke JSON", ex);
        }
    }

    private String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return truncate(forwarded.split(",")[0].trim(), 64);
        }
        return truncate(request.getRemoteAddr(), 64);
    }

    @Nullable
    private String truncate(@Nullable String value, int maxLen) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
