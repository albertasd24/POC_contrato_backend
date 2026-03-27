package com.gia.poccontratos.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** DTO de transferencia para un bloque de firma de contrato. */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TemplateSignatureDto {

    private Long id;

    private String roleLabel;

    private String nameVariable;
    private String idVariable;
    private String positionVariable;
    private Integer displayOrder;
}