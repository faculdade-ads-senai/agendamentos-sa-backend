package com.agendaSa.medicos.repository;

import com.agendaSa.medicos.entity.Medico;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.*;

import java.util.Optional;

public interface MedicoRepository extends JpaRepository<Medico, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Medico m where m.id = :id")
    Optional<Medico> buscarParaAtualizar(Long id);
}
