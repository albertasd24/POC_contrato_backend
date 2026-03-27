package com.gia.poccontratos.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashMap;
import java.util.Map;

/**
 * DTO para solicitar la generación de un contrato PDF.
 *
 * <p>El mapa {@code data} contiene los valores reales para cada variable
 * de la plantilla. Las claves deben coincidir exactamente con los
 * {@code varKey} registrados en la plantilla.</p>
 *
 * <p>Ejemplo:
 * <pre>
 * {
 *   "templateId": 1,
 *   "data": {
 *     "nombre_contratante": "Sonia Ramos Salazar",
 *     "cedula_contratante": "39.742.425",
 *     "fecha_inicio": "02/02/2026"
 *   }
 * }
 * </pre>
 * </p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GenerateContractDto {


    private Long templateId;

    /**
     * Mapa de valores para resolver las variables.
     * Clave: varKey de la variable. Valor: dato real del contrato.
     */
    @Builder.Default
    private Map<String, String> data = new HashMap<>();
}