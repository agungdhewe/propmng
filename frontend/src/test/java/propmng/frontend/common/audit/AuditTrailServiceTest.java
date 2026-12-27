package propmng.frontend.common.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditTrailServiceTest {

    @Test
    void recordPersistsSerializedPayloadAndRequestMetadata() {
        AuditLogRepository repository = mock(AuditLogRepository.class);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        AuditTrailService service = new AuditTrailService(repository, new ObjectMapper());

        UUID entityId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID refId = UUID.randomUUID();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Forwarded-For", "203.0.113.10, 10.0.0.1");
        request.addHeader("User-Agent", "JUnit-Test");

        service.record(
            entityId, actorId, "LEASE_CONTRACT", "PRICE_UPDATE",
            "lease_contract", refId,
            Map.of("rent", 1000000), Map.of("rent", 1200000),
            "Penyesuaian eskalasi tahunan", request
        );

        ArgumentCaptor<AuditLogEntry> captor = ArgumentCaptor.forClass(AuditLogEntry.class);
        verify(repository).save(captor.capture());

        AuditLogEntry saved = captor.getValue();
        assertThat(saved.getEntityId()).isEqualTo(entityId);
        assertThat(saved.getActorUserId()).isEqualTo(actorId);
        assertThat(saved.getModuleCode()).isEqualTo("LEASE_CONTRACT");
        assertThat(saved.getAction()).isEqualTo("PRICE_UPDATE");
        assertThat(saved.getIpAddress()).isEqualTo("203.0.113.10");
        assertThat(saved.getBeforeData()).contains("1000000");
        assertThat(saved.getAfterData()).contains("1200000");
        assertThat(saved.getCreatedAt()).isNotNull();
    }
}
