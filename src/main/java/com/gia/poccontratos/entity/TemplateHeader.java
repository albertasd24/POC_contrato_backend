package com.gia.poccontratos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Embeddable
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TemplateHeader {
    @Column(name = "header_title")
    private String title;

    @Column(name = "header_logo_url", columnDefinition = "TEXT")
    private String logoUrl;  // base64 data URL o URL HTTP

    @Column(name = "header_logo_width")
    private String logoWidth;  // "120px"

    @Column(name = "header_logo_height")
    private String logoHeight; // "60px"

    @Column(name = "header_logo_position")
    private String logoPosition; // "left", "center", "right"

    @Column(name = "header_show_divider")
    private Boolean showDivider;

}
