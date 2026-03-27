package com.gia.poccontratos.services;

import com.gia.poccontratos.entity.ContractTemplate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperReport;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Servicio de caché en memoria para reportes Jasper compilados.
 *
 * <h2>¿Por qué es necesario?</h2>
 * <p>Compilar un JRXML a {@link JasperReport} es costoso en CPU (parse XML,
 * validación, compilación de expresiones Java). Si tenemos 100 contratos a
 * generar de la misma plantilla, no tiene sentido compilar 100 veces el mismo
 * reporte. Con este caché, la compilación ocurre <strong>una sola vez por
 * versión de plantilla</strong> y el resultado vive en RAM.</p>
 *
 * <h2>Clave de caché</h2>
 * <p>La clave tiene el formato {@code "templateId-vVersion"}, por ejemplo
 * {@code "3-v5"}. Esto garantiza que si la plantilla cambia (versión sube a v6),
 * la clave anterior queda huérfana y la próxima generación recompila
 * automáticamente con el JRXML actualizado.</p>
 *
 * <h2>¿Es seguro en concurrencia?</h2>
 * <p>Sí. {@link ConcurrentHashMap#computeIfAbsent} garantiza que aunque lleguen
 * 50 hilos al mismo tiempo pidiendo la misma clave inexistente, la función de
 * compilación se ejecuta <strong>una sola vez</strong>. Los demás hilos
 * esperan y reciben el resultado compilado.</p>
 *
 * <h2>¿Qué pasa si el servidor se reinicia?</h2>
 * <p>El caché se pierde porque es en memoria. La primera generación después
 * del reinicio recompila la plantilla (costo único). Para persistir entre
 * reinicios podrías serializar el {@link JasperReport} a un campo BYTEA en BD,
 * pero con 1-5 plantillas no es necesario.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class JasperCacheService {
    private final JrxmlBuilderService jrxmlBuilder;

    /**
     * Mapa en memoria que almacena los reportes ya compilados.
     * Clave: "templateId-vVersion" → Valor: JasperReport compilado.
     */
    private final ConcurrentHashMap<String, JasperReport> cache
            = new ConcurrentHashMap<>();

    /**
     * Obtiene el {@link JasperReport} compilado para la plantilla dada.
     *
     * <p>Si ya existe en caché para esa versión, lo devuelve directamente
     * sin ninguna operación costosa. Si no existe (primera vez o versión nueva),
     * construye el JRXML, lo compila y lo almacena en caché.</p>
     *
     * @param template plantilla con {@code id} y {@code version} definidos
     * @return reporte Jasper compilado, listo para {@code JasperFillManager}
     * @throws RuntimeException si el JRXML generado tiene errores de compilación
     */
    public JasperReport getOrCompile(ContractTemplate template) {
        String cacheKey = buildCacheKey(template);

        return cache.computeIfAbsent(cacheKey, key -> {
            log.info("Compilando JRXML para plantilla id={} version={} — cacheKey={}",
                    template.getId(), template.getVersion(), key);

            String jrxml = jrxmlBuilder.build(template);

            try {
                JasperReport report = JasperCompileManager.compileReport(
                        new ByteArrayInputStream(
                                jrxml.getBytes(StandardCharsets.UTF_8)
                        )
                );
                log.info("Compilación exitosa — cacheKey={}", key);
                return report;

            } catch (Exception e) {
                log.error("Error compilando JRXML — cacheKey={}: {}", key, e.getMessage());
                throw new RuntimeException(
                        "Error al compilar la plantilla de contrato: " + e.getMessage(), e
                );
            }
        });
    }

    /**
     * Invalida todas las entradas del caché para una plantilla específica.
     *
     * <p>Debe llamarse cada vez que se guarda una nueva versión de la plantilla
     * desde el frontend. La próxima generación de PDF recompilará el JRXML
     * actualizado automáticamente.</p>
     *
     * @param templateId id de la plantilla cuyo caché se debe invalidar
     */
    public void evict(Long templateId) {
        String prefix = templateId + "-v";
        int removed = (int) cache.keySet().stream()
                .filter(key -> key.startsWith(prefix))
                .peek(cache::remove)
                .count();
        log.info("Caché invalidado para plantilla id={} — {} entradas eliminadas",
                templateId, removed);
    }

    /**
     * Limpia todo el caché. Útil para pruebas o mantenimiento.
     */
    public void evictAll() {
        cache.clear();
        log.info("Caché de Jasper limpiado completamente");
    }

    /**
     * Devuelve el número de reportes actualmente en caché.
     * Útil para monitoreo o endpoints de health.
     *
     * @return cantidad de entradas en caché
     */
    public int size() {
        return cache.size();
    }

    /**
     * Construye la clave única de caché para una versión de plantilla.
     * Formato: {@code "templateId-vVersion"} → ej: {@code "3-v5"}
     *
     * @param template plantilla con id y version
     * @return clave de caché
     */
    private String buildCacheKey(ContractTemplate template) {
        return template.getId() + "-v" + template.getVersion();
    }
}
