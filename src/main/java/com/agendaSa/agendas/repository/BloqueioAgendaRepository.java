package com.agendaSa.agendas.repository;

import com.agendaSa.agendas.model.BloqueioAgenda;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface BloqueioAgendaRepository extends JpaRepository<BloqueioAgenda, Long> {
    Optional<BloqueioAgenda> findByIdAndMedico_Id(Long id, Long medicoId);

    List<BloqueioAgenda> findByMedico_IdAndAtivoTrueOrderByInicioAsc(Long medicoId);

    List<BloqueioAgenda>
            findByMedico_IdAndAtivoTrueAndInicioLessThanAndFimGreaterThanOrderByInicioAsc(
                    Long medicoId, OffsetDateTime fim, OffsetDateTime inicio);
}
