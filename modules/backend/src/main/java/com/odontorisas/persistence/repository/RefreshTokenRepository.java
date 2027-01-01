package com.odontorisas.persistence.repository;

import com.odontorisas.common.SessionKind;
import com.odontorisas.persistence.entity.RefreshToken;
import com.odontorisas.persistence.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /** Un token solo se encuentra desde su propio tipo de sesión (add-platform-console design.md D1). */
    Optional<RefreshToken> findByTokenHashAndKind(String tokenHash, SessionKind kind);

    void deleteByUser(User user);

    /**
     * Borrado atómico por hash (bulk delete) que devuelve el número de filas
     * afectadas. Permite consumir el refresh token de forma segura ante
     * concurrencia: solo un consumidor obtiene {@code 1}; el resto obtiene
     * {@code 0} sin provocar un {@code StaleStateException}.
     */
    @Modifying
    @Query("delete from RefreshToken rt where rt.tokenHash = :tokenHash and rt.kind = :kind")
    int deleteByTokenHashAndKind(@Param("tokenHash") String tokenHash, @Param("kind") SessionKind kind);

    /**
     * Cierra todas las sesiones del usuario, en todas las clínicas y también la de plataforma
     * ({@code refresh_tokens.user_id} es global; add-platform-console design.md D1):
     * bulk delete, sin cargar las filas ({@code update-authentication-my-profile} design.md D2).
     */
    @Modifying
    @Query("delete from RefreshToken rt where rt.user.id = :userId")
    int deleteAllOfUser(@Param("userId") Long userId);
}
