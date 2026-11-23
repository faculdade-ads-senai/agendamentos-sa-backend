package com.agendaSa.agendas.repository;

import com.agendaSa.agendas.model.AgendaMedico;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AgendaMedicoRepository extends JpaRepository<AgendaMedico, Long> {
    List<AgendaMedico> findByMedico_IdOrderByDiaSemanaAscHoraInicioAsc(Long medicoId);

    List<AgendaMedico> findByMedico_IdAndAtivoTrueOrderByDiaSemanaAscHoraInicioAsc(Long medicoId);
}
