package com.cbtis134.sistema.repository;

import com.cbtis134.sistema.model.ImportacionSabana;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ImportacionSabanaRepository extends MongoRepository<ImportacionSabana, String> {
    List<ImportacionSabana> findTop20ByOrderByFechaImportacionDesc();
}
