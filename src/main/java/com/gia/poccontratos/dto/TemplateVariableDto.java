package com.gia.poccontratos.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO de transferencia para una variable de plantilla.
 * Recibido desde el frontend Angular y devuelto en respuestas.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TemplateVariableDto {
    private Long id;

    private String varKey;

    private String label;

    private String varType;
    private Boolean required;
    private Integer displayOrder;
}
