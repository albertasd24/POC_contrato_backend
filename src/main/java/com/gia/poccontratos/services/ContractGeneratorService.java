package com.gia.poccontratos.services;

import com.gia.poccontratos.entity.ContractTemplate;
import com.gia.poccontratos.entity.TemplateVariable;
import com.gia.poccontratos.exception.TemplateNotFoundException;
import com.gia.poccontratos.repository.ContractTemplateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.sf.jasperreports.engine.JREmptyDataSource;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Servicio que orquesta la generación de contratos PDF.
 *
 * <h2>Flujo completo de generación</h2>
 * <ol>
 *   <li>Carga la plantilla desde BD (con variables y firmas)</li>
 *   <li>Valida que todas las variables requeridas tengan valor</li>
 *   <li>Formatea los valores según el tipo de cada variable</li>
 *   <li>Obtiene el {@link JasperReport} compilado (desde caché o compila)</li>
 *   <li>Rellena el reporte con los parámetros</li>
 *   <li>Exporta a bytes PDF y los devuelve al controller</li>
 * </ol>
 *
 * <p>El costo de compilación solo ocurre en la primera generación o cuando
 * la plantilla fue modificada. Las generaciones siguientes usan el reporte
 * cacheado en {@link JasperCacheService}, haciendo el proceso casi instantáneo.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ContractGeneratorService {

    private final ContractTemplateRepository templateRepository;
    private final JasperCacheService         jasperCache;

    /**
     * Genera un PDF de contrato resolviendo las variables con los datos provistos.
     *
     * @param templateId id de la plantilla a usar
     * @param data       mapa de varKey → valor real para resolver las variables
     * @return array de bytes del PDF generado
     * @throws TemplateNotFoundException si la plantilla no existe o está inactiva
     * @throws IllegalArgumentException  si faltan variables requeridas
     * @throws RuntimeException          si Jasper falla al generar el PDF
     */
    public byte[] generate(Long templateId, Map<String, String> data) {
        log.info("Iniciando generación de contrato — templateId={}", templateId);

        // 1. Cargar plantilla
        ContractTemplate template = templateRepository.findById(templateId)
                .filter(ContractTemplate::getActive)
                .orElseThrow(() -> new TemplateNotFoundException(
                        "Plantilla no encontrada o inactiva: " + templateId));

        // 2. Validar variables requeridas
        validateRequiredVariables(template.getVariables(), data);

        // 3. Formatear valores según tipo
        Map<String, Object> params = buildJasperParams(template.getVariables(), data);
// ══════════════════════════════════════════════════════════════
        // 4. NUEVO: Agregar parámetros del header
        // ══════════════════════════════════════════════════════════════
        addHeaderParams(params, template);
        // 4. Obtener reporte compilado (desde caché)
        JasperReport report = jasperCache.getOrCompile(template);

        // 5. Rellenar y exportar
        try {
            JasperPrint print = JasperFillManager.fillReport(
                    report,
                    params,
                    new JREmptyDataSource()
            );

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            JasperExportManager.exportReportToPdfStream(print, out);

            log.info("PDF generado exitosamente — templateId={} tamaño={}bytes",
                    templateId, out.size());

            return out.toByteArray();

        } catch (JRException e) {
            log.error("Error generando PDF — templateId={}: {}", templateId, e.getMessage());
            throw new RuntimeException("Error al generar el contrato PDF: " + e.getMessage(), e);
        }
    }

    /**
     * Valida que todas las variables marcadas como requeridas tengan
     * un valor no vacío en el mapa de datos.
     *
     * @param variables  lista de variables declaradas en la plantilla
     * @param data       mapa con los valores provistos
     * @throws IllegalArgumentException con el listado de variables faltantes
     */
    private void validateRequiredVariables(List<TemplateVariable> variables,
                                           Map<String, String> data) {
        List<String> missing = variables.stream()
                .filter(TemplateVariable::getRequired)
                .filter(v -> !data.containsKey(v.getVarKey())
                        || data.get(v.getVarKey()).isBlank())
                .map(v -> v.getVarKey() + " (" + v.getLabel() + ")")
                .collect(Collectors.toList());

        if (!missing.isEmpty()) {
            throw new IllegalArgumentException(
                    "Variables requeridas sin valor: " + String.join(", ", missing));
        }
    }

    /**
     * Construye el mapa de parámetros para Jasper formateando cada valor
     * según el tipo declarado en la variable.
     *
     * <p>Tipos y su formateo:
     * <ul>
     *   <li>{@code text} — sin transformación</li>
     *   <li>{@code date} — se envía tal cual (ya viene formateado del frontend)</li>
     *   <li>{@code currency} — sin transformación (frontend envía "$1.000.000")</li>
     *   <li>{@code number} — sin transformación</li>
     *   <li>{@code id} — sin transformación</li>
     * </ul>
     * </p>
     *
     * @param variables variables declaradas con su tipo
     * @param data      valores crudos del request
     * @return mapa listo para {@code JasperFillManager.fillReport()}
     */
    private Map<String, Object> buildJasperParams(List<TemplateVariable> variables,
                                                  Map<String, String> data) {
        Map<String, Object> params = new HashMap<>();

        for (TemplateVariable v : variables) {
            String raw = data.getOrDefault(v.getVarKey(), "");
            // Aquí podrías agregar formateo por tipo si el frontend no lo hace
            // Por ahora todos van como String directamente
            params.put(v.getVarKey(), raw);
        }

        return params;
    }

    private void addHeaderParams(Map<String, Object> params, ContractTemplate template) {
        var header = template.getHeader();
        if (header == null) {
            // Valores por defecto vacíos para evitar NullPointer en Jasper
            params.put("headerTitle", "");
            params.put("headerLogoBase64", "");
            params.put("headerShowDivider", true);
            return;
        }

        params.put("headerTitle", header.getTitle() != null ? header.getTitle() : "");
        params.put("headerLogoBase64", header.getLogoUrl() != null ? header.getLogoUrl() : "");
        params.put("headerShowDivider", header.getShowDivider() != null ? header.getShowDivider() : true);

        log.debug("Header params agregados — title={}, hasLogo={}",
                header.getTitle(),
                header.getLogoUrl() != null && !header.getLogoUrl().isEmpty());
    }
}