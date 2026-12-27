package propmng.frontend.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUserEntity, UUID> {

    @Query("SELECT u FROM AppUserEntity u WHERE LOWER(u.username) = LOWER(:username)")
    Optional<AppUserEntity> findByUsernameIgnoreCase(@Param("username") String username);

    @Query(value = """
        SELECT DISTINCT r.code
        FROM user_entity_access uea
        JOIN app_role r ON r.id = uea.role_id
        WHERE uea.user_id = :userId AND r.is_active = TRUE
        """, nativeQuery = true)
    List<String> findActiveRoleCodes(@Param("userId") UUID userId);
}
