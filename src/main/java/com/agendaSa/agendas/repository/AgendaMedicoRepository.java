package com.agendaSa.agendas.repository;

import com.agendaSa.agendas.entity.AgendaMedico;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AgendaMedicoRepository extends JpaRepository<AgendaMedico, Long> {
    List<AgendaMedico> findByMedicoIdAndAtivoTrueOrderByDiaSemanaAscHoraInicioAsc(Long medicoId);

    List<AgendaMedico> findByMedicoIdOrderByDiaSemanaAscHoraInicioAsc(Long medicoId);
}
