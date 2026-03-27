package com.gia.poccontratos.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class TemplateHeaderDTO {
    private String title;
    private String logoUrl;
    private String logoWidth;
    private String logoHeight;
    private String logoPosition;
    private Boolean showDivider;
}
