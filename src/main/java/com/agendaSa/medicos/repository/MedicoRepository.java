package com.agendaSa.medicos.repository;

import com.agendaSa.medicos.model.Medico;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface MedicoRepository
        extends JpaRepository<Medico, Long>, JpaSpecificationExecutor<Medico> {
    boolean existsByCrmAndUfCrmAndIdNot(String crm, String ufCrm, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Medico m where m.id = :id")
    Optional<Medico> buscarPorIdComBloqueio(@Param("id") Long id);

    boolean existsByUsuario_Id(Long usuarioId);

    boolean existsByCrmAndUfCrm(String crm, String ufCrm);
}
