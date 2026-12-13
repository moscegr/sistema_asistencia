package com.cbtis134.sistema.repository;

import com.cbtis134.sistema.model.PadreFamilia;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PadreFamiliaRepository extends MongoRepository<PadreFamilia, String> {
    Optional<PadreFamilia> findByTelefono(String telefono);
    boolean existsByTelefono(String telefono);
    List<PadreFamilia> findByHijosNcontrolContaining(String ncontrol);
}
