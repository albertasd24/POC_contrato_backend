package com.gia.poccontratos.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * DTO para generación masiva de contratos.
 *
 * <p>Recibe una plantilla y un arreglo de mapas de datos,
 * uno por cada contrato a generar.</p>
 *
 * <p>Ejemplo:
 * <pre>
 * {
 *   "templateId": 1,
 *   "outputMode": "ZIP",
 *   "contracts": [
 *     { "nombre_contratante": "Juan", "cedula_contratante": "123" },
 *     { "nombre_contratante": "María", "cedula_contratante": "456" }
 *   ]
 * }
 * </pre>
 * </p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BulkGenerateDto {

    private Long templateId;

    /**
     * Modo de salida:
     * ZIP  → un archivo ZIP con un PDF por contrato
     * SINGLE → un solo PDF con todos los contratos concatenados
     * BOTH → genera ambos
     */
    @Builder.Default
    private String outputMode = "ZIP";

    /**
     * Lista de mapas de variables. Cada mapa = un contrato.
     * Máximo 500 contratos por solicitud.
     */
    private List<Map<String, String>> contracts;
}
