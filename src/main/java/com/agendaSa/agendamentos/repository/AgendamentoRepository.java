package com.agendaSa.agendamentos.repository;

import com.agendaSa.agendamentos.model.Agendamento;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.*;

import java.util.Optional;

public interface AgendamentoRepository
        extends JpaRepository<Agendamento, Long>, JpaSpecificationExecutor<Agendamento> {
    @Query("select a.medico.id from Agendamento a where a.id=:id")
    Optional<Long> medicoId(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Agendamento a where a.id=:id")
    Optional<Agendamento> bloquear(long id);
}
