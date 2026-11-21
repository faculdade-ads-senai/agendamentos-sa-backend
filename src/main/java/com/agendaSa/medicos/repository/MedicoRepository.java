package com.agendaSa.medicos.repository;

import com.agendaSa.medicos.entity.Medico;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicoRepository extends JpaRepository<Medico, Long> {
    boolean existsByUsuario_Id(Long usuarioId);
    boolean existsByCrmAndUfCrm(String crm, String ufCrm);
}
