package com.agendaSa.convites.repository;

import com.agendaSa.convites.model.ConviteUsuario;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface ConviteRepository extends JpaRepository<ConviteUsuario, Long> {
    Optional<ConviteUsuario> findByTokenHash(String hash);
    @Query("select c.usuarioId from ConviteUsuario c where c.tokenHash = :hash")
    Optional<Long> usuarioDoToken(@Param("hash") String hash);
    List<ConviteUsuario> findByUsuarioIdOrderByIdDesc(long usuarioId);
}