package propmng.frontend.auth;

import java.io.Serializable;
import java.util.List;
import java.util.UUID;

public record UserSessionPrincipal(
    UUID userId,
    String username,
    String fullName,
    List<String> roles
) implements Serializable {
}
