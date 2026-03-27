package com.gia.poccontratos.mappers;

import com.gia.poccontratos.dto.ContractTemplateDto;
import com.gia.poccontratos.dto.TemplateHeaderDTO;
import com.gia.poccontratos.dto.TemplateSignatureDto;
import com.gia.poccontratos.dto.TemplateVariableDto;
import com.gia.poccontratos.entity.ContractTemplate;
import com.gia.poccontratos.entity.TemplateHeader;
import com.gia.poccontratos.entity.TemplateSignature;
import com.gia.poccontratos.entity.TemplateVariable;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Mapper manual entre entidades JPA y DTOs.
 *
 * <p>Se prefiere mapper manual sobre MapStruct para mantener control
 * explícito de qué campos se mapean, evitando exponer datos sensibles
 * accidentalmente en las respuestas.</p>
 */
@Component
public class ContractTemplateMapper {

    /**
     * Convierte una entidad {@link ContractTemplate} a su DTO de respuesta.
     *
     * @param entity entidad persistida en BD
     * @return DTO con todos los campos visibles al frontend
     */
    public ContractTemplateDto toDto(ContractTemplate entity) {
        return ContractTemplateDto.builder()
                .id(entity.getId())
                .name(entity.getName())
                .description(entity.getDescription())
                .htmlContent(entity.getHtmlContent())
                .version(entity.getVersion())
                .active(entity.getActive())
                .updatedAt(entity.getUpdatedAt())
                .variables(entity.getVariables().stream()
                        .map(this::toVariableDto)
                        .toList())
                .signatures(entity.getSignatures().stream()
                        .map(this::toSignatureDto)
                        .toList())
                .header(toHeaderDto(entity.getHeader()))
                .build();
    }

    /**
     * Convierte un DTO entrante del frontend a entidad JPA.
     * No asigna {@code id} ni {@code version} — eso lo gestiona el servicio.
     *
     * @param dto DTO recibido del frontend
     * @return entidad lista para persistir (sin id si es nueva)
     */
    public ContractTemplate toEntity(ContractTemplateDto dto) {
        ContractTemplate entity = ContractTemplate.builder()
                .name(dto.getName())
                .description(dto.getDescription())
                .htmlContent(dto.getHtmlContent())
                .active(dto.getActive() != null ? dto.getActive() : true)
                .build();

        List<TemplateVariable> vars = dto.getVariables().stream()
                .map(v -> toVariableEntity(v, entity))
                .toList();
        List<TemplateSignature> sigs = dto.getSignatures().stream()
                .map(s -> toSignatureEntity(s, entity))
                .toList();

        entity.replaceVariables(vars);
        entity.replaceSignatures(sigs);
        return entity;
    }

    // ── Variables ────────────────────────────────────────────────────

    private TemplateVariableDto toVariableDto(TemplateVariable v) {
        return TemplateVariableDto.builder()
                .id(v.getId())
                .varKey(v.getVarKey())
                .label(v.getLabel())
                .varType(v.getVarType())
                .required(v.getRequired())
                .displayOrder(v.getDisplayOrder())
                .build();
    }

    private TemplateVariable toVariableEntity(TemplateVariableDto dto,
                                              ContractTemplate template) {
        return TemplateVariable.builder()
                .template(template)
                .varKey(dto.getVarKey())
                .label(dto.getLabel())
                .varType(dto.getVarType() != null ? dto.getVarType() : "text")
                .required(dto.getRequired() != null ? dto.getRequired() : true)
                .displayOrder(dto.getDisplayOrder() != null ? dto.getDisplayOrder() : 0)
                .build();
    }

    // ── Firmas ───────────────────────────────────────────────────────

    private TemplateSignatureDto toSignatureDto(TemplateSignature s) {
        return TemplateSignatureDto.builder()
                .id(s.getId())
                .roleLabel(s.getRoleLabel())
                .nameVariable(s.getNameVariable())
                .idVariable(s.getIdVariable())
                .positionVariable(s.getPositionVariable())
                .displayOrder(s.getDisplayOrder())
                .build();
    }

    private TemplateSignature toSignatureEntity(TemplateSignatureDto dto,
                                                ContractTemplate template) {
        return TemplateSignature.builder()
                .template(template)
                .roleLabel(dto.getRoleLabel())
                .nameVariable(dto.getNameVariable())
                .idVariable(dto.getIdVariable())
                .positionVariable(dto.getPositionVariable())
                .displayOrder(dto.getDisplayOrder() != null ? dto.getDisplayOrder() : 0)
                .build();
    }

    /**
     * Convierte la entidad TemplateHeader a DTO.
     * Retorna null si el header no está configurado.
     */
    private TemplateHeaderDTO toHeaderDto(TemplateHeader h) {
        if (h == null) return null;
        return TemplateHeaderDTO.builder()
                .title(h.getTitle())
                .logoUrl(h.getLogoUrl())
                .logoWidth(h.getLogoWidth())
                .logoHeight(h.getLogoHeight())
                .logoPosition(h.getLogoPosition())
                .showDivider(h.getShowDivider())
                .build();
    }

    /**
     * Convierte el DTO del header a entidad embebida.
     * Retorna null si no hay header en el DTO.
     */
    public TemplateHeader toHeaderEntity(TemplateHeaderDTO dto) {
        if (dto == null) return null;
        return TemplateHeader.builder()
                .title(dto.getTitle())
                .logoUrl(dto.getLogoUrl())
                .logoWidth(dto.getLogoWidth())
                .logoHeight(dto.getLogoHeight())
                .logoPosition(dto.getLogoPosition() != null ? dto.getLogoPosition() : "left")
                .showDivider(dto.getShowDivider() != null ? dto.getShowDivider() : true)
                .build();
    }
}