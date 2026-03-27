package com.gia.poccontratos.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Respuesta inmediata al iniciar una generación masiva.
 * El frontend usa el jobId para consultar el estado.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BulkJobResponseDto {
    private String jobId;
    private String status;       // PENDING, PROCESSING, DONE, ERROR
    private int totalContracts;
    private String message;
}