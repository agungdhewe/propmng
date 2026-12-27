package propmng.frontend.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.Nullable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import propmng.frontend.common.audit.AuditTrailService;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Endpoint autentikasi session untuk aplikasi frontend.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long LOCK_MINUTES = 15;
    private static final String MODULE_CODE = "AUTH_RBAC";

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditTrailService auditTrailService;

    public AuthController(
        AppUserRepository userRepository,
        PasswordEncoder passwordEncoder,
        AuditTrailService auditTrailService
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.passwordEncoder = Objects.requireNonNull(passwordEncoder);
        this.auditTrailService = Objects.requireNonNull(auditTrailService);
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("token", token.getToken());
    }

    @PostMapping("/login")
    @Transactional
    public ResponseEntity<?> login(
        @Valid @RequestBody LoginRequest request,
        HttpServletRequest httpRequest,
        HttpServletResponse httpResponse
    ) {
        AppUserEntity user = userRepository.findByUsernameIgnoreCase(request.username().trim()).orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("message", "Username atau password tidak valid"));
        }

        Instant now = Instant.now();
        if ("INACTIVE".equals(user.getStatus())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("message", "Akun tidak aktif"));
        }

        Instant lockedUntil = user.getLockedUntil();
        if ("LOCKED".equals(user.getStatus()) && lockedUntil != null && lockedUntil.isAfter(now)) {
            return ResponseEntity.status(HttpStatus.LOCKED)
                .body(Map.of("message", "Akun terkunci sementara, coba lagi nanti"));
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            user.markLoginFailure(now, MAX_FAILED_ATTEMPTS, LOCK_MINUTES);
            userRepository.save(user);
            auditTrailService.record(
                null, user.getId(), MODULE_CODE, "LOGIN_FAILED",
                "app_user", user.getId(), null,
                Map.of("failedLoginCount", user.getFailedLoginCount(), "status", user.getStatus()),
                "Password tidak valid", httpRequest
            );
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("message", "Username atau password tidak valid"));
        }

        user.markLoginSuccess(now);
        userRepository.save(user);

        List<String> roles = userRepository.findActiveRoleCodes(user.getId());
        UserSessionPrincipal principal = new UserSessionPrincipal(
            user.getId(), user.getUsername(), user.getFullName(), roles
        );

        List<SimpleGrantedAuthority> authorities = roles.stream()
            .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
            .toList();

        Authentication auth = UsernamePasswordAuthenticationToken.authenticated(principal, null, authorities);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        new HttpSessionSecurityContextRepository().saveContext(context, httpRequest, httpResponse);

        auditTrailService.record(
            null, user.getId(), MODULE_CODE, "LOGIN_SUCCESS",
            "app_user", user.getId(), null, Map.of("username", user.getUsername()),
            null, httpRequest
        );

        return ResponseEntity.ok(principal);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserSessionPrincipal principal) {
            auditTrailService.record(
                null, principal.userId(), MODULE_CODE, "LOGOUT",
                "app_user", principal.userId(), null, null, null, request
            );
        }
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public ResponseEntity<UserSessionPrincipal> me(@Nullable Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof UserSessionPrincipal principal)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(principal);
    }
}
