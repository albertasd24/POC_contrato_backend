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
 * Bloque de firma que aparece al final del contrato generado.
 *
 * <p>Cada campo de nombre, cédula y cargo es una referencia a una variable
 * de la plantilla en formato {@code {{varKey}}}, que se resuelve con los
 * datos reales al momento de generar el PDF.</p>
 *
 * <p>Ejemplo de uso:
 * <pre>
 *   roleLabel        = "EL CONTRATANTE"
 *   nameVariable     = "{{nombre_contratante}}"
 *   idVariable       = "{{cedula_contratante}}"
 *   positionVariable = "{{cargo_contratante}}"
 * </pre>
 * </p>
 */
@Entity
@Table(name = "template_signatures")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TemplateSignature {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_id", nullable = false)
    private ContractTemplate template;

    /** Título del rol firmante. Ej: "EL CONTRATANTE", "EL CONTRATISTA" */
    @Column(name = "role_label", nullable = false, length = 200)
    private String roleLabel;

    /** Variable que contiene el nombre completo del firmante. Ej: {@code {{nombre_contratante}}} */
    @Column(name = "name_variable", length = 100)
    private String nameVariable;

    /** Variable que contiene la cédula o NIT del firmante */
    @Column(name = "id_variable", length = 100)
    private String idVariable;

    /** Variable que contiene el cargo o rol del firmante */
    @Column(name = "position_variable", length = 100)
    private String positionVariable;

    /** Orden de aparición izquierda a derecha en el bloque de firmas */
    @Column(name = "display_order")
    @Builder.Default
    private Integer displayOrder = 0;
}