package com.gia.poccontratos.controller;

import com.gia.poccontratos.dto.BulkGenerateDto;
import com.gia.poccontratos.dto.BulkJobResponseDto;
import com.gia.poccontratos.dto.BulkJobStatusDto;
import com.gia.poccontratos.dto.ContractTemplateDto;
import com.gia.poccontratos.dto.GenerateContractDto;
import com.gia.poccontratos.services.BulkContractService;
import com.gia.poccontratos.services.ContractGeneratorService;
import com.gia.poccontratos.services.ContractTemplateService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controlador REST para gestión de plantillas de contratos y generación de PDFs.
 *
 * <p>Todos los endpoints están bajo {@code /api/contract-templates}.
 * El frontend Angular consume estos endpoints directamente.</p>
 */
@RestController
@RequestMapping("contract-templates")
@RequiredArgsConstructor
public class ContractTemplateController {

    private final ContractTemplateService templateService;
    private final ContractGeneratorService generatorService;
    private final BulkContractService bulkService;

    /**
     * Lista todas las plantillas activas.
     * Usado por el componente de listado en Angular.
     */
    @GetMapping
    public ResponseEntity<List<ContractTemplateDto>> findAll() {
        return ResponseEntity.ok(templateService.findAll());
    }

    /**
     * Obtiene una plantilla por id incluyendo variables y firmas.
     * Usado por el editor Angular al cargar una plantilla existente.
     *
     * @param id identificador de la plantilla
     */
    @GetMapping("/{id}")
    public ResponseEntity<ContractTemplateDto> findById(@PathVariable Long id) {
        return ResponseEntity.ok(templateService.findById(id));
    }

    /**
     * Crea una nueva plantilla de contrato.
     * Llamado desde el editor Angular al guardar por primera vez.
     *
     * @param dto datos de la plantilla con variables y firmas
     * @return plantilla creada con id asignado y status 201
     */
    @PostMapping
    public ResponseEntity<ContractTemplateDto> create(
             @RequestBody ContractTemplateDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(templateService.create(dto));
    }

    /**
     * Actualiza una plantilla existente.
     * Incrementa versión e invalida caché Jasper automáticamente.
     *
     * @param id  id de la plantilla
     * @param dto datos actualizados
     */
    @PutMapping("/{id}")
    public ResponseEntity<ContractTemplateDto> update(
            @PathVariable Long id,
            @RequestBody ContractTemplateDto dto) {
        return ResponseEntity.ok(templateService.update(id, dto));
    }

    /**
     * Desactiva una plantilla (soft delete).
     *
     * @param id id de la plantilla a desactivar
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deactivate(@PathVariable Long id) {
        templateService.deactivate(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Genera un contrato PDF con los datos reales provistos.
     *
     * <p>El PDF se devuelve como bytes con Content-Type {@code application/pdf}.
     * El frontend puede abrirlo en una nueva pestaña o descargarlo.</p>
     *
     * @param dto contiene el templateId y el mapa de variables con valores reales
     * @return bytes del PDF con headers para descarga
     */
    @PostMapping("/generate")
    public ResponseEntity<byte[]> generate(
             @RequestBody GenerateContractDto dto) {
        byte[] pdf = generatorService.generate(dto.getTemplateId(), dto.getData());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"contrato.pdf\"")
                .body(pdf);
    }

    /**
     * Inicia la generación masiva de contratos de forma asíncrona.
     * Responde inmediatamente con un jobId para seguimiento.
     *
     * @param dto lista de contratos con sus datos y modo de salida
     * @return jobId y estado inicial PENDING
     */
    @PostMapping("/generate/bulk")
    public ResponseEntity<BulkJobResponseDto> generateBulk(
             @RequestBody BulkGenerateDto dto) {
        return ResponseEntity.accepted()
                .body(bulkService.startBulkGeneration(dto));
    }

    /**
     * Consulta el estado de un job de generación masiva.
     * El frontend llama este endpoint cada 2-3 segundos hasta status=DONE.
     *
     * @param jobId identificador del job
     */
    @GetMapping("/generate/bulk/{jobId}/status")
    public ResponseEntity<BulkJobStatusDto> getBulkStatus(
            @PathVariable String jobId) {
        return ResponseEntity.ok(bulkService.getJobStatus(jobId));
    }

    /**
     * Descarga el ZIP con todos los PDFs individuales.
     * Solo disponible cuando status=DONE y zipReady=true.
     * El archivo se elimina de memoria tras la descarga.
     *
     * @param jobId identificador del job
     */
    @GetMapping("/generate/bulk/{jobId}/download/zip")
    public ResponseEntity<byte[]> downloadZip(@PathVariable String jobId) {
        byte[] zip = bulkService.getZipResult(jobId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "application/zip")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"contratos_" + jobId + ".zip\"")
                .body(zip);
    }

    /**
     * Descarga el PDF único con todos los contratos concatenados.
     * Solo disponible cuando status=DONE y singlePdfReady=true.
     * El archivo se elimina de memoria tras la descarga.
     *
     * @param jobId identificador del job
     */
    @GetMapping("/generate/bulk/{jobId}/download/pdf")
    public ResponseEntity<byte[]> downloadSinglePdf(@PathVariable String jobId) {
        byte[] pdf = bulkService.getSinglePdfResult(jobId);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"contratos_" + jobId + ".pdf\"")
                .body(pdf);
    }


}
