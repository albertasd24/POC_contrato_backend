package com.gia.poccontratos.services;

import com.gia.poccontratos.dto.BulkGenerateDto;
import com.gia.poccontratos.dto.BulkJobResponseDto;
import com.gia.poccontratos.dto.BulkJobStatusDto;
import com.gia.poccontratos.entity.ContractTemplate;
import com.gia.poccontratos.exception.TemplateNotFoundException;
import com.gia.poccontratos.repository.ContractTemplateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.sf.jasperreports.engine.JREmptyDataSource;
import net.sf.jasperreports.engine.JRPrintPage;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Servicio de generación masiva de contratos PDF.
 *
 * <h2>Flujo asíncrono</h2>
 * <ol>
 *   <li>El controller llama {@code startBulkGeneration()} y responde inmediatamente con un jobId</li>
 *   <li>{@code @Async} ejecuta {@code processBulkJob()} en un hilo separado</li>
 *   <li>El frontend consulta {@code getJobStatus(jobId)} cada N segundos</li>
 *   <li>Cuando status=DONE, descarga el ZIP o PDF único con {@code getJobResult()}</li>
 * </ol>
 *
 * <h2>Caché de reportes</h2>
 * <p>Al usar {@link JasperCacheService}, los 100 contratos de la misma plantilla
 * usan el mismo {@link JasperReport} compilado en RAM sin recompilar.</p>
 */
@Slf4j
@Service
public class BulkContractService {
    private final ContractTemplateRepository templateRepository;
    private final JasperCacheService         jasperCache;

    /**
     * Jobs en memoria: jobId → estado del job.
     * Para producción escalaría a Redis, pero para 1-5 plantillas es suficiente.
     */
    private final ConcurrentHashMap<String, BulkJobStatusDto> jobs
            = new ConcurrentHashMap<>();

    /**
     * Resultados en memoria: jobId → bytes del archivo generado.
     * Se limpian automáticamente después de ser descargados.
     */
    private final ConcurrentHashMap<String, byte[]> zipResults
            = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, byte[]> singlePdfResults
            = new ConcurrentHashMap<>();

    public BulkContractService(ContractTemplateRepository templateRepository,
                               JasperCacheService jasperCache) {
        this.templateRepository = templateRepository;
        this.jasperCache        = jasperCache;
    }

    /**
     * Inicia la generación masiva de forma asíncrona.
     * Responde inmediatamente con un jobId para seguimiento.
     *
     * @param dto solicitud con templateId, outputMode y lista de contratos
     * @return respuesta inmediata con jobId y estado PENDING
     */
    public BulkJobResponseDto startBulkGeneration(BulkGenerateDto dto) {
        String jobId = UUID.randomUUID().toString();

        // Registrar el job como PENDING
        jobs.put(jobId, BulkJobStatusDto.builder()
                .jobId(jobId)
                .status("PENDING")
                .totalContracts(dto.getContracts().size())
                .processed(0)
                .failed(0)
                .zipReady(false)
                .singlePdfReady(false)
                .build());

        // Lanzar procesamiento asíncrono
        processBulkJobAsync(jobId, dto);

        log.info("Job masivo iniciado — jobId={} total={} mode={}",
                jobId, dto.getContracts().size(), dto.getOutputMode());

        return BulkJobResponseDto.builder()
                .jobId(jobId)
                .status("PENDING")
                .totalContracts(dto.getContracts().size())
                .message("Generación iniciada. Use el jobId para consultar el estado.")
                .build();
    }

    /**
     * Procesa el job masivo en un hilo separado.
     * Genera cada contrato, construye ZIP y/o PDF único según outputMode.
     *
     * @param jobId identificador del job
     * @param dto   datos de la solicitud
     */
    @Async("contractExecutor")
    public void processBulkJobAsync(String jobId, BulkGenerateDto dto) {
        updateStatus(jobId, "PROCESSING", 0, 0, null);

        try {
            ContractTemplate template = templateRepository
                    .findById(dto.getTemplateId())
                    .filter(ContractTemplate::getActive)
                    .orElseThrow(() -> new TemplateNotFoundException(
                            "Plantilla no encontrada: " + dto.getTemplateId()));

            // Compilar/obtener reporte desde caché UNA SOLA VEZ
            // Todos los contratos del batch usan el mismo JasperReport
            JasperReport report = jasperCache.getOrCompile(template);

            List<byte[]> pdfs     = new ArrayList<>();
            List<JasperPrint> prints = new ArrayList<>(); // para PDF único
            int processed = 0;
            int failed    = 0;

            for (int i = 0; i < dto.getContracts().size(); i++) {
                Map<String, String> contractData = dto.getContracts().get(i);
                try {
                    // Construir parámetros Jasper
                    Map<String, Object> params = new HashMap<>(contractData);

                    JasperPrint print = JasperFillManager.fillReport(
                            report, params, new JREmptyDataSource()
                    );

                    // Para ZIP: exportar cada uno a bytes
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    JasperExportManager.exportReportToPdfStream(print, out);
                    pdfs.add(out.toByteArray());

                    // Para PDF único: guardar el JasperPrint para concatenar
                    if ("SINGLE".equals(dto.getOutputMode()) ||
                            "BOTH".equals(dto.getOutputMode())) {
                        prints.add(print);
                    }

                    processed++;
                    // Actualizar progreso cada 10 contratos
                    if (processed % 10 == 0) {
                        updateStatus(jobId, "PROCESSING", processed, failed, null);
                    }

                } catch (Exception e) {
                    failed++;
                    log.warn("Error generando contrato {} del job {}: {}",
                            i + 1, jobId, e.getMessage());
                }
            }

            // Generar ZIP
            boolean zipReady = false;
            if ("ZIP".equals(dto.getOutputMode()) || "BOTH".equals(dto.getOutputMode())) {
                byte[] zip = buildZip(pdfs, template.getName());
                zipResults.put(jobId, zip);
                zipReady = true;
                log.info("ZIP generado — jobId={} archivos={} tamaño={}bytes",
                        jobId, pdfs.size(), zip.length);
            }

            // Generar PDF único concatenado
            boolean singleReady = false;
            if ("SINGLE".equals(dto.getOutputMode()) || "BOTH".equals(dto.getOutputMode())) {
                byte[] singlePdf = buildSinglePdf(prints);
                singlePdfResults.put(jobId, singlePdf);
                singleReady = true;
                log.info("PDF único generado — jobId={} páginas={} tamaño={}bytes",
                        jobId, prints.size(), singlePdf.length);
            }

            // Marcar como DONE
            BulkJobStatusDto status = jobs.get(jobId);
            status.setStatus("DONE");
            status.setProcessed(processed);
            status.setFailed(failed);
            status.setZipReady(zipReady);
            status.setSinglePdfReady(singleReady);
            jobs.put(jobId, status);

            log.info("Job completado — jobId={} procesados={} fallidos={}",
                    jobId, processed, failed);

        } catch (Exception e) {
            log.error("Error crítico en job masivo — jobId={}: {}", jobId, e.getMessage());
            updateStatus(jobId, "ERROR", 0, 0, e.getMessage());
        }
    }

    /**
     * Consulta el estado actual de un job.
     *
     * @param jobId identificador del job
     * @return estado actual con progreso
     */
    public BulkJobStatusDto getJobStatus(String jobId) {
        return Optional.ofNullable(jobs.get(jobId))
                .orElseThrow(() -> new IllegalArgumentException(
                        "Job no encontrado: " + jobId));
    }

    /**
     * Obtiene el ZIP generado y lo elimina de memoria.
     *
     * @param jobId identificador del job
     * @return bytes del ZIP
     */
    public byte[] getZipResult(String jobId) {
        byte[] zip = zipResults.remove(jobId);
        if (zip == null) throw new IllegalArgumentException(
                "ZIP no disponible para job: " + jobId);
        return zip;
    }

    /**
     * Obtiene el PDF único generado y lo elimina de memoria.
     *
     * @param jobId identificador del job
     * @return bytes del PDF único
     */
    public byte[] getSinglePdfResult(String jobId) {
        byte[] pdf = singlePdfResults.remove(jobId);
        if (pdf == null) throw new IllegalArgumentException(
                "PDF único no disponible para job: " + jobId);
        return pdf;
    }

    /**
     * Construye un archivo ZIP con un PDF por contrato.
     * Cada archivo se nombra contrato_001.pdf, contrato_002.pdf, etc.
     *
     * @param pdfs       lista de bytes de cada PDF
     * @param baseName   nombre base para los archivos dentro del ZIP
     * @return bytes del ZIP
     */
    private byte[] buildZip(List<byte[]> pdfs, String baseName) throws Exception {
        ByteArrayOutputStream zipOut = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(zipOut)) {
            for (int i = 0; i < pdfs.size(); i++) {
                String filename = String.format("%s_%03d.pdf",
                        baseName.replaceAll("[^a-zA-Z0-9_]", "_"), i + 1);
                zip.putNextEntry(new ZipEntry(filename));
                zip.write(pdfs.get(i));
                zip.closeEntry();
            }
        }
        return zipOut.toByteArray();
    }

    /**
     * Concatena múltiples {@link JasperPrint} en un solo PDF.
     * Útil para imprimir todos los contratos en una sola operación.
     *
     * @param prints lista de reportes rellenos
     * @return bytes del PDF único con todos los contratos
     */
    private byte[] buildSinglePdf(List<JasperPrint> prints) throws Exception {
        if (prints.isEmpty()) return new byte[0];

        // Combinar todas las páginas en el primer JasperPrint
        JasperPrint combined = prints.get(0);
        for (int i = 1; i < prints.size(); i++) {
            for (JRPrintPage page : prints.get(i).getPages()) {
                combined.addPage(page);
            }
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        JasperExportManager.exportReportToPdfStream(combined, out);
        return out.toByteArray();
    }

    private void updateStatus(String jobId, String status,
                              int processed, int failed, String error) {
        BulkJobStatusDto dto = jobs.getOrDefault(jobId,
                BulkJobStatusDto.builder().jobId(jobId).build());
        dto.setStatus(status);
        dto.setProcessed(processed);
        dto.setFailed(failed);
        dto.setErrorMessage(error);
        jobs.put(jobId, dto);
    }
}
