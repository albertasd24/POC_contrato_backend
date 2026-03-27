package com.gia.poccontratos.repository;

import com.gia.poccontratos.entity.ContractTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

/**
 * Repositorio JPA para plantillas de contratos.
 * Spring Data genera la implementación automáticamente.
 */
public interface ContractTemplateRepository extends JpaRepository<ContractTemplate, Long> {

    /**
     * Devuelve solo las plantillas activas, ordenadas por nombre.
     * Usado en el listado del frontend.
     *
     * @return lista de plantillas activas
     */
    List<ContractTemplate> findByActiveTrueOrderByNameAsc();

    /**
     * Verifica si ya existe una plantilla con ese nombre (para validación).
     *
     * @param name  nombre a verificar
     * @param id    id a excluir (para edición — excluye la misma plantilla)
     * @return {@code true} si existe un duplicado
     */
    @Query("SELECT COUNT(t) > 0 FROM ContractTemplate t " +
            "WHERE t.name = :name AND (:id IS NULL OR t.id <> :id)")
    boolean existsByNameAndIdNot(String name, Long id);
}