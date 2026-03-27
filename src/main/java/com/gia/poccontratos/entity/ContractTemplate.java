package com.gia.poccontratos.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Entidad principal que representa una plantilla de contrato.
 * Almacena el contenido HTML editable desde el frontend Angular,
 * junto con sus variables detectadas y bloques de firma configurables.
 *
 * <p>El {@code htmlContent} es el HTML crudo con marcadores {@code {{variable}}}
 * que el backend convierte a JRXML dinámicamente para Jasper Reports.</p>
 */
@Entity
@Table(name = "contract_templates")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class ContractTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Nombre descriptivo de la plantilla. Ej: "Contrato prestación de servicios" */
    @Column(nullable = false, length = 200)
    private String name;

    /** Descripción opcional del uso de esta plantilla */
    @Column(length = 500)
    private String description;

    /**
     * Contenido HTML del cuerpo del contrato con marcadores {@code {{variable}}}.
     * Este campo es el que edita el usuario desde Angular con el editor Quill.
     * Se convierte a JRXML en tiempo de ejecución mediante {@code JrxmlBuilderService}.
     */
    @Column(name = "html_content", columnDefinition = "TEXT", nullable = false)
    private String htmlContent;

    /**
     * Versión de la plantilla. Se incrementa en cada guardado.
     * Usada como clave de caché en {@code JasperCacheService} para invalidar
     * el reporte compilado cuando el contenido cambia.
     */
    @Column(nullable = false)
    @Builder.Default
    private Integer version = 1;

    /** Indica si la plantilla está disponible para generar contratos */
    @Column(nullable = false)
    @Builder.Default
    private Boolean active = true;

    /**
     * Variables declaradas para esta plantilla.
     * Se sincronizan automáticamente desde el frontend al detectar
     * marcadores {@code {{variable}}} en el HTML.
     */
    @OneToMany(
            mappedBy = "template",
            cascade = CascadeType.ALL,
            orphanRemoval = true,
            fetch = FetchType.EAGER
    )
    @OrderBy("displayOrder ASC")
    @Builder.Default
    private List<TemplateVariable> variables = new ArrayList<>();

    /**
     * Bloques de firma que aparecen al final del contrato generado.
     * Cada bloque referencia variables para nombre, cédula y cargo del firmante.
     */
    @OneToMany(
            mappedBy = "template",
            cascade = CascadeType.ALL,
            orphanRemoval = true,
            fetch = FetchType.EAGER
    )
    @OrderBy("displayOrder ASC")
    @Builder.Default
    private List<TemplateSignature> signatures = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Embedded
    private TemplateHeader header;

    /**
     * Incrementa la versión y limpia el caché de Jasper asociado.
     * Debe llamarse antes de cada {@code save()} cuando el HTML cambia.
     */
    public void incrementVersion() {
        this.version = (this.version == null ? 1 : this.version) + 1;
    }

    /**
     * Reemplaza completamente las variables sincronizando con las nuevas.
     * Evita inconsistencias al hacer clear + addAll en la misma transacción.
     *
     * @param newVariables lista nueva de variables del frontend
     */
    public void replaceVariables(List<TemplateVariable> newVariables) {
        this.variables.clear();
        newVariables.forEach(v -> v.setTemplate(this));
        this.variables.addAll(newVariables);
    }

    /**
     * Reemplaza completamente los bloques de firma.
     *
     * @param newSignatures lista nueva de firmas del frontend
     */
    public void replaceSignatures(List<TemplateSignature> newSignatures) {
        this.signatures.clear();
        newSignatures.forEach(s -> s.setTemplate(this));
        this.signatures.addAll(newSignatures);
    }

}
