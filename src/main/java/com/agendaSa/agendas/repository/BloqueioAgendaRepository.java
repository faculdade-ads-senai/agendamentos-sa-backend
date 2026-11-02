package com.agendaSa.agendas.repository;

import com.agendaSa.agendas.entity.BloqueioAgenda;

import org.springframework.data.jpa.repository.*;

import java.time.OffsetDateTime;
import java.util.*;

public interface BloqueioAgendaRepository extends JpaRepository<BloqueioAgenda, Long> {
    Optional<BloqueioAgenda> findByIdAndMedicoId(Long id, Long medicoId);

    List<BloqueioAgenda> findByMedicoIdAndAtivoTrueOrderByInicioAsc(Long medicoId);

    @Query(
            "select b from BloqueioAgenda b where b.medico.id=:medicoId and b.ativo=true and"
                + " b.inicio < :fim and b.fim > :inicio")
    List<BloqueioAgenda> buscarSobrepostos(
            Long medicoId, OffsetDateTime inicio, OffsetDateTime fim);
}
