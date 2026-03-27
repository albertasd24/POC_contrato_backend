package com.gia.poccontratos.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
/**
 * DTO principal de plantilla de contrato.
 * Usado tanto para recibir datos del frontend como para enviar respuestas.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ContractTemplateDto {

    private Long id;

   private String name;

    private String description;

    private String htmlContent;

    private Integer version;
    private Boolean active;
    private LocalDateTime updatedAt;

    @Builder.Default
    private List<TemplateVariableDto> variables = new ArrayList<>();

    @Builder.Default
    private List<TemplateSignatureDto> signatures = new ArrayList<>();

    private TemplateHeaderDTO header;
}
