package com.gia.poccontratos.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BulkJobStatusDto {
    private String jobId;
    private String status;        // PENDING, PROCESSING, DONE, ERROR
    private int totalContracts;
    private int processed;
    private int failed;
    private String errorMessage;
    private boolean zipReady;
    private boolean singlePdfReady;
}