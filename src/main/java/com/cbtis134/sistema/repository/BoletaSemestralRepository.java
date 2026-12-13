package com.cbtis134.sistema.repository;

import com.cbtis134.sistema.model.BoletaSemestral;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BoletaSemestralRepository extends MongoRepository<BoletaSemestral, String> {
    Optional<BoletaSemestral> findFirstByNoControlAndPeriodo(String noControl, String periodo);
    List<BoletaSemestral> findByNoControlOrderByPeriodoDesc(String noControl);
    List<BoletaSemestral> findByPeriodo(String periodo);
    List<BoletaSemestral> findByPeriodoAndGrupo(String periodo, String grupo);
}
