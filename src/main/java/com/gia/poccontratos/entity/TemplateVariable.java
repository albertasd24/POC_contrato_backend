package com.gia.poccontratos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Representa una variable declarada dentro de una plantilla de contrato.
 *
 * <p>Cada variable corresponde a un marcador {@code {{varKey}}} en el HTML
 * y contiene metadata para el frontend (etiqueta, tipo) y para el backend
 * (cómo formatear el valor al generar el PDF).</p>
 *
 * <p>Tipos soportados:
 * <ul>
 *   <li>{@code text} — texto plano sin transformación</li>
 *   <li>{@code date} — fecha formateada como DD/MM/YYYY</li>
 *   <li>{@code currency} — número formateado como moneda colombiana</li>
 *   <li>{@code number} — número entero o decimal</li>
 *   <li>{@code id} — cédula o NIT con puntos separadores</li>
 * </ul>
 * </p>
 */
@Entity
@Table(name = "template_variables")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TemplateVariable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_id", nullable = false)
    private ContractTemplate template;

    /**
     * Clave de la variable sin llaves. Ej: {@code nombre_contratante}.
     * Debe coincidir exactamente con el marcador {@code {{nombre_contratante}}} en el HTML.
     */
    @Column(name = "var_key", nullable = false, length = 100)
    private String varKey;

    /** Etiqueta legible para el usuario. Ej: "Nombre del Contratante" */
    @Column(nullable = false, length = 200)
    private String label;

    /**
     * Tipo de dato de la variable.
     * Usado para formatear el valor antes de insertarlo en el PDF.
     */
    @Column(name = "var_type", nullable = false, length = 50)
    @Builder.Default
    private String varType = "text";

    /** Si es {@code true}, el generador lanzará error si el valor no se provee */
    @Column(nullable = false)
    @Builder.Default
    private Boolean required = true;

    /** Orden de aparición en el panel de variables del frontend */
    @Column(name = "display_order")
    @Builder.Default
    private Integer displayOrder = 0;
}
