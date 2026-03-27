package com.gia.poccontratos.services;

import com.gia.poccontratos.dto.ContractTemplateDto;
import com.gia.poccontratos.entity.ContractTemplate;
import com.gia.poccontratos.entity.TemplateSignature;
import com.gia.poccontratos.entity.TemplateVariable;
import com.gia.poccontratos.exception.TemplateNotFoundException;
import com.gia.poccontratos.mappers.ContractTemplateMapper;
import com.gia.poccontratos.repository.ContractTemplateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Servicio de negocio para gestión de plantillas de contratos.
 * Orquesta las operaciones CRUD y coordina la invalidación del caché Jasper.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ContractTemplateService {

    private final ContractTemplateRepository repository;
    private final ContractTemplateMapper mapper;
    private final JasperCacheService         jasperCache;

    /**
     * Devuelve todas las plantillas activas ordenadas por nombre.
     *
     * @return lista de DTOs de plantillas activas
     */
    @Transactional(readOnly = true)
    public List<ContractTemplateDto> findAll() {
        return repository.findByActiveTrueOrderByNameAsc()
                .stream()
                .map(mapper::toDto)
                .toList();
    }

    /**
     * Busca una plantilla por su id.
     *
     * @param id identificador de la plantilla
     * @return DTO con todos los datos incluyendo variables y firmas
     * @throws TemplateNotFoundException si no existe
     */
    @Transactional(readOnly = true)
    public ContractTemplateDto findById(Long id) {
        return repository.findById(id)
                .map(mapper::toDto)
                .orElseThrow(() -> new TemplateNotFoundException(
                        "Plantilla no encontrada: " + id));
    }

    /**
     * Crea una nueva plantilla de contrato.
     *
     * <p>No invalida caché porque es nueva y no tiene entradas previas.</p>
     *
     * @param dto datos de la plantilla desde el frontend
     * @return DTO de la plantilla creada con su id asignado
     */
    @Transactional
    public ContractTemplateDto create(ContractTemplateDto dto) {
        ContractTemplate entity = mapper.toEntity(dto);
        entity.setVersion(1);
        ContractTemplate saved = repository.save(entity);
        log.info("Plantilla creada — id={} name={}", saved.getId(), saved.getName());
        return mapper.toDto(saved);
    }

    /**
     * Actualiza una plantilla existente.
     *
     * <p>Incrementa la versión para invalidar el caché de Jasper asociado.
     * La próxima generación de PDF recompilará el JRXML con el nuevo contenido.</p>
     *
     * @param id  id de la plantilla a actualizar
     * @param dto nuevos datos del frontend
     * @return DTO actualizado con la nueva versión
     * @throws TemplateNotFoundException si la plantilla no existe
     */
    @Transactional
    public ContractTemplateDto update(Long id, ContractTemplateDto dto) {
        ContractTemplate existing = repository.findById(id)
                .orElseThrow(() -> new TemplateNotFoundException(
                        "Plantilla no encontrada: " + id));
        log.info("=== Header recibido del frontend: {} ===", dto.getHeader());


        // Actualizar campos
        existing.setName(dto.getName());
        existing.setDescription(dto.getDescription());
        existing.setHtmlContent(dto.getHtmlContent());
        if (dto.getHeader() != null) {
            existing.setHeader(mapper.toHeaderEntity(dto.getHeader()));
        } else {
            existing.setHeader(null);
        }

        // Sincronizar variables (reemplaza completamente)
        List<TemplateVariable> newVars = dto.getVariables().stream()
                .map(v -> TemplateVariable.builder()
                        .template(existing)
                        .varKey(v.getVarKey())
                        .label(v.getLabel())
                        .varType(v.getVarType() != null ? v.getVarType() : "text")
                        .required(v.getRequired() != null ? v.getRequired() : true)
                        .displayOrder(v.getDisplayOrder() != null ? v.getDisplayOrder() : 0)
                        .build())
                .toList();
        existing.replaceVariables(newVars);

        // Sincronizar firmas
        List<TemplateSignature> newSigs = dto.getSignatures().stream()
                .map(s -> TemplateSignature.builder()
                        .template(existing)
                        .roleLabel(s.getRoleLabel())
                        .nameVariable(s.getNameVariable())
                        .idVariable(s.getIdVariable())
                        .positionVariable(s.getPositionVariable())
                        .displayOrder(s.getDisplayOrder() != null ? s.getDisplayOrder() : 0)
                        .build())
                .toList();
        existing.replaceSignatures(newSigs);

        // Incrementar versión → invalida caché automáticamente en la próxima generación
        existing.incrementVersion();

        // Invalidar caché de versiones anteriores
        jasperCache.evict(id);

        ContractTemplate saved = repository.save(existing);
        log.info("Plantilla actualizada — id={} version={}", saved.getId(), saved.getVersion());
        return mapper.toDto(saved);
    }

    /**
     * Desactiva lógicamente una plantilla (soft delete).
     * No elimina de BD para preservar historial de contratos generados.
     *
     * @param id id de la plantilla a desactivar
     * @throws TemplateNotFoundException si no existe
     */
    @Transactional
    public void deactivate(Long id) {
        ContractTemplate template = repository.findById(id)
                .orElseThrow(() -> new TemplateNotFoundException(
                        "Plantilla no encontrada: " + id));
        template.setActive(false);
        jasperCache.evict(id);
        repository.save(template);
        log.info("Plantilla desactivada — id={}", id);
    }
}
