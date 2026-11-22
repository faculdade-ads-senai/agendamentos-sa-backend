package com.agendaSa.usuarios.repository;

import com.agendaSa.usuarios.model.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    Optional<Usuario> findByGoogleSub(String googleSub);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> lockById(@org.springframework.data.repository.query.Param("id") long id);
    Optional<Usuario> findByEmailIgnoreCase(String email);
    boolean existsByCpfIndiceAndIdNot(String cpfIndice, long id);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCaseAndIdNot(String email, long id);
}
