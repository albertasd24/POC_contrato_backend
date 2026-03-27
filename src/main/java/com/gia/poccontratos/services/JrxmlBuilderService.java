package com.gia.poccontratos.services;

import com.gia.poccontratos.entity.ContractTemplate;
import com.gia.poccontratos.entity.TemplateHeader;
import com.gia.poccontratos.entity.TemplateSignature;
import com.gia.poccontratos.entity.TemplateVariable;
import com.gia.poccontratos.record.HtmlSegment;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Servicio responsable de construir el JRXML dinámicamente a partir de
 * una {@link ContractTemplate} almacenada en base de datos.
 *
 * <p><strong>¿Por qué generar JRXML en código y no tenerlo en disco?</strong></p>
 * <p>Porque el contenido de la plantilla es dinámico (lo edita el usuario
 * desde Angular). Generar el JRXML en memoria permite que cualquier cambio
 * en la plantilla se refleje en el siguiente PDF sin ningún redeploy.</p>
 *
 * <p><strong>Estructura del JRXML generado:</strong></p>
 * <ul>
 *   <li>Parámetros: uno por cada {@link TemplateVariable} declarada</li>
 *   <li>Encabezado: vacío por defecto, extensible para logos</li>
 *   <li>Cuerpo: el HTML del contrato con {@code $P{varKey}} resueltos</li>
 *   <li>Pie de firma: tabla HTML con los bloques de firma configurados</li>
 *   <li>Footer: número de página</li>
 * </ul>
 */
@Service
public class JrxmlBuilderService {

    private final TableParserService tableParser;

    public JrxmlBuilderService(TableParserService tableParser) {
        this.tableParser = tableParser;
    }

    /**
     * Construye el XML completo de un reporte Jasper a partir de la plantilla.
     *
     * <p><strong>Restricción del schema JRXML:</strong> Jasper solo permite un único
     * elemento {@code <detail>} por reporte. Para manejar contenido mixto
     * (texto + tablas), se usa un único {@code <detail>} con {@code <frame>}
     * internos que agrupan cada segmento con coordenadas Y relativas.</p>
     */
    public String build(ContractTemplate template) {
        String parameters       = buildParameters(template.getVariables(), template.getSignatures());
        String headerParams     = template.getHeader() != null ? buildHeaderParameters() : "";
        String pageHeader       = buildPageHeader(template.getHeader());
        String signaturesFields = buildSignaturesFields(template.getSignatures());

        boolean hasHeader = template.getHeader() != null
                && (!isBlank(template.getHeader().getTitle()) || !isBlank(template.getHeader().getLogoUrl()));
        int detailHeight = hasHeader ? 670 : 740;

        List<HtmlSegment> segments = tableParser.extractSegments(template.getHtmlContent());
        boolean hasTables = segments.stream().anyMatch(s -> s.type() == HtmlSegment.Type.TABLE);

        String detailBlock;
        String summaryBand;

        if (hasTables) {
            detailBlock = buildDetailBeforeFirstTable(segments, detailHeight);
            summaryBand = buildSummaryWithTableAndAfter(segments, signaturesFields);
        } else {
            detailBlock = buildSingleDetail(
                    convertMarkersToJasperExpressions(template.getHtmlContent()),
                    detailHeight);
            summaryBand = """
            <summary>
                <band height="100" splitType="Stretch">
                    %s
                </band>
            </summary>
            """.formatted(signaturesFields);
        }

        return """
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE jasperReport PUBLIC
    "-//JasperReports//DTD Report Design//EN"
    "http://jasperreports.sourceforge.net/dtds/jasperreport.dtd">
<jasperReport
    xmlns="http://jasperreports.sourceforge.net/jasperreports"
    xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
    xsi:schemaLocation="http://jasperreports.sourceforge.net/jasperreports
        http://jasperreports.sourceforge.net/xsd/jasperreport.xsd"
    name="contract_%d"
    pageWidth="595"
    pageHeight="842"
    columnWidth="515"
    leftMargin="40"
    rightMargin="40"
    topMargin="20"
    bottomMargin="20"
    whenNoDataType="AllSectionsNoDetail"
    uuid="%s">
    %s
    %s
    %s
    %s
    <pageFooter>
        <band height="25">
            <textField>
                <reportElement x="0" y="5" width="515" height="20"/>
                <textElement textAlignment="Center">
                    <font fontName="SansSerif" size="8"/>
                </textElement>
                <textFieldExpression>
                    <![CDATA["Página " + $V{PAGE_NUMBER} + " de " + $V{PAGE_COUNT}]]>
                </textFieldExpression>
            </textField>
        </band>
    </pageFooter>
    %s
</jasperReport>
""".formatted(
                template.getId(),
                java.util.UUID.randomUUID(),
                parameters,
                headerParams,
                pageHeader,
                detailBlock,
                summaryBand
        );
    }

    private String buildDetailBeforeFirstTable(List<HtmlSegment> segments, int detailHeight) {
        StringBuilder html = new StringBuilder();
        for (HtmlSegment segment : segments) {
            if (segment.type() == HtmlSegment.Type.TABLE) break;
            html.append(segment.content());
        }
        if (html.isEmpty()) return "<detail><band height=\"1\"/></detail>";

        // Cuando hay tablas, el detail NO debe tener altura fija grande —
        // solo la altura mínima necesaria para que Jasper lo acepte.
        // El textField con isStretchWithOverflow pagina el texto y
        // el summary con la tabla aparece inmediatamente después.
        return """
    <detail>
        <band height="1" splitType="Stretch">
            <textField isStretchWithOverflow="true" isBlankWhenNull="true">
                <reportElement x="0" y="0" width="515" height="1"
                    stretchType="RelativeToBandHeight"/>
                <textElement textAlignment="Justified" markup="html">
                    <font fontName="SansSerif" size="10"/>
                </textElement>
                <textFieldExpression>
                    <![CDATA[%s]]>
                </textFieldExpression>
            </textField>
        </band>
    </detail>
    """.formatted(convertMarkersToJasperExpressions(html.toString()));
    }
    // ══════════════════════════════════════════════════════════════════
    // DETAIL: flujo simple (sin tablas) y flujo mixto (con tablas)
    // ══════════════════════════════════════════════════════════════════

    /**
     * Flujo original — un solo {@code <detail>} con un textField HTML con stretch.
     * Se usa cuando el contenido NO tiene tablas.
     */
    private String buildSingleDetail(String bodyExpression, int detailHeight) {
        return """
    <detail>
        <band height="%d" splitType="Stretch">
            <textField isStretchWithOverflow="true" isBlankWhenNull="true">
                <reportElement x="0" y="0" width="515" height="%d"
                    stretchType="RelativeToBandHeight"/>
                <textElement textAlignment="Justified" markup="html">
                    <font fontName="SansSerif" size="10"/>
                </textElement>
                <textFieldExpression>
                    <![CDATA[%s]]>
                </textFieldExpression>
            </textField>
        </band>
    </detail>
    """.formatted(detailHeight, detailHeight - 110, bodyExpression);
    }

    /**
     * Flujo mixto — un único {@code <detail>} con {@code <frame>} por segmento.
     *
     * <p><strong>Por qué frames y no múltiples detail:</strong> El schema JRXML
     * solo permite un {@code <detail>}. Los {@code <frame>} son contenedores
     * internos que agrupan elementos con coordenadas Y relativas a sí mismos,
     * y se apilan verticalmente dentro del band usando {@code positionType="Float"}.</p>
     *
     * <p>Cada frame tiene su propio {@code splitType="Stretch"} para crecer
     * con el contenido sin pisar al siguiente.</p>
     */
    /**
     * Flujo mixto — un único {@code <detail>} con {@code <frame>} por segmento.
     *
     * CAMBIO: En lugar de usar positionType="Float" (que Jasper reordena
     * visualmente poniendo las tablas primero), se calculan coordenadas Y
     * absolutas acumuladas para cada frame, garantizando el orden correcto.
     *
     * El band necesita altura suficiente para todos los segmentos; se usa
     * splitType="Stretch" para que Jasper pagine cuando se desborde.
     */
    /**
     * NUEVO ENFOQUE: En lugar de frames separados, todo el contenido
     * (texto + tablas) se concatena como HTML y se pasa a un único textField
     * con markup="html". Jasper renderiza el HTML en orden, respetando la
     * secuencia original del documento.
     *
     * Esto elimina completamente el problema de ordenamiento de frames.
     */
    /**
     * SOLUCIÓN DEFINITIVA: Todo el contenido va en un único textField con markup="html".
     * Las tablas se convierten a HTML usando SOLO los tags que Jasper soporta:
     * <table>, <tr>, <td> SIN atributos style (Jasper los ignora o falla con ellos).
     * El orden texto→tabla→texto queda garantizado por el orden del HTML string.
     */
    private String buildMixedDetail(List<HtmlSegment> segments, int detailHeight) {
        StringBuilder fullHtml = new StringBuilder();

        for (HtmlSegment segment : segments) {
            if (segment.type() == HtmlSegment.Type.TEXT) {
                String cleanContent = segment.content()
                        .replaceAll("(?si)<colgroup[^>]*>.*?</colgroup>", "")
                        .replaceAll("(?si)<caption[^>]*>.*?</caption>", "")
                        .trim();
                if (!cleanContent.isEmpty()) {
                    fullHtml.append(cleanContent);
                }
            } else {
                // Convertir tabla a HTML básico que Jasper SÍ renderiza
                fullHtml.append(buildTableAsHtml(segment.content()));
            }
        }

        String bodyExpression = convertMarkersToJasperExpressions(fullHtml.toString());
        return buildSingleDetail(bodyExpression, detailHeight);
    }

    /**
     * Convierte la tabla a HTML minimalista compatible con Jasper.
     *
     * Jasper markup="html" soporta <table> con estos atributos específicos:
     * - border, cellpadding, cellspacing en el <table>
     * - bgcolor en <tr> y <td>
     * - width en <td>
     * NO soporta: style="...", class="...", thead, tbody, th (los trata como td)
     *
     * Se añade un <br/> antes y después para separar visualmente del texto.
     */
    private String buildTableAsHtml(String tableHtml) {
        List<List<String>> rows = tableParser.parseTable(tableHtml);
        if (rows.isEmpty()) return "";

        int totalWidth = 515;
        int colCount   = rows.stream().mapToInt(List::size).max().orElse(1);
        int colWidth   = totalWidth / colCount;

        StringBuilder sb = new StringBuilder();
        sb.append("<br/>");
        sb.append("<table border=\"1\" cellpadding=\"3\" cellspacing=\"0\">");

        for (int r = 0; r < rows.size(); r++) {
            List<String> cells = rows.get(r);
            boolean isHeader   = (r == 0);

            // bgcolor en lugar de style para compatibilidad con Jasper
            sb.append(isHeader ? "<tr bgcolor=\"#E8E8E8\">" : "<tr>");

            for (int c = 0; c < cells.size(); c++) {
                // Calcular width de la última columna para llenar el espacio
                int x     = c * colWidth;
                int width = (c == colCount - 1) ? totalWidth - x : colWidth;

                String cellContent = cells.get(c);
                // Escapar caracteres especiales XML dentro del contenido
                cellContent = cellContent
                        .replace("&", "&amp;")
                        .replace("<", "&lt;")
                        .replace(">", "&gt;");

                if (isHeader) {
                    sb.append("<td width=\"").append(width).append("\">")
                            .append("<b>").append(cellContent).append("</b>")
                            .append("</td>");
                } else {
                    sb.append("<td width=\"").append(width).append("\">")
                            .append(cellContent)
                            .append("</td>");
                }
            }
            sb.append("</tr>");
        }

        sb.append("</table>");
        sb.append("<br/>");
        return sb.toString();
    }

    /**
     * Estima la altura en píxeles de un bloque HTML basándose en el
     * número de caracteres de texto plano (sin tags).
     *
     * Lógica:
     *  1. Elimina todos los tags HTML para obtener solo el texto visible.
     *  2. Calcula cuántas líneas ocupa ese texto en un ancho de 515px
     *     asumiendo font SansSerif 10pt (~6.5px por carácter, ~79 chars/línea).
     *  3. Añade líneas extra por cada párrafo (margen entre párrafos).
     *  4. Multiplica por la altura de línea (16px) y agrega padding.
     *
     * Esto es mucho más preciso que contar </p> cuando el texto viene
     * como un único bloque largo sin muchos saltos explícitos.
     */
    private int estimateTextHeight(String html) {
        // 1. Extraer texto plano eliminando todos los tags
        String plainText = html.replaceAll("<[^>]+>", "").trim();

        // 2. Caracteres por línea: ancho 515px / ~6.5px por char = ~79 chars
        int charsPerLine = 79;
        int charCount    = plainText.length();
        int wrappedLines = (int) Math.ceil((double) charCount / charsPerLine);

        // 3. Contar párrafos para añadir espacio entre ellos (4px margin * 2)
        int paragraphs = 0;
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile("</p>",
                        java.util.regex.Pattern.CASE_INSENSITIVE).matcher(html);
        while (m.find()) paragraphs++;

        // 4. Altura total: líneas × 16px + párrafos × 8px (margen) + padding 10px
        int height = wrappedLines * 16 + paragraphs * 8 + 10;

        // Mínimo 30px, sin límite superior (el frame crece con isStretchWithOverflow)
        return Math.max(30, height);
    }

    private String buildSummaryWithTableAndAfter(List<HtmlSegment> segments,
                                                 String signaturesFields) {
        StringBuilder content = new StringBuilder();
        int currentY = 0;
        boolean foundFirstTable = false;

        for (HtmlSegment segment : segments) {
            if (!foundFirstTable && segment.type() == HtmlSegment.Type.TEXT) continue;
            foundFirstTable = true;

            if (segment.type() == HtmlSegment.Type.TABLE) {
                int tableHeight = estimateTableHeight(segment.content());
                content.append(buildTableFrame(segment.content(), currentY));
                currentY += tableHeight;
            } else {
                String cleanContent = segment.content()
                        .replaceAll("(?si)<colgroup[^>]*>.*?</colgroup>", "")
                        .replaceAll("(?si)<caption[^>]*>.*?</caption>", "")
                        .trim();
                if (cleanContent.isEmpty()) continue;

                String expr = convertMarkersToJasperExpressions(cleanContent);
                // Altura del frame de texto: suficiente para el contenido
                // El textField con isStretchWithOverflow maneja el desbordamiento
                int textHeight = 200;

                content.append("""
            <frame>
                <reportElement x="0" y="%d" width="515" height="%d"
                    stretchType="RelativeToBandHeight"
                    uuid="%s"/>
                <textField isStretchWithOverflow="true" isBlankWhenNull="true">
                    <reportElement x="0" y="0" width="515" height="%d"
                        stretchType="RelativeToBandHeight"
                        uuid="%s"/>
                    <textElement textAlignment="Justified" markup="html">
                        <font fontName="SansSerif" size="10"/>
                    </textElement>
                    <textFieldExpression><![CDATA[%s]]></textFieldExpression>
                </textField>
            </frame>
            """.formatted(
                        currentY, textHeight,
                        java.util.UUID.randomUUID(),
                        textHeight,
                        java.util.UUID.randomUUID(),
                        expr));
                currentY += textHeight;
            }
        }

        // Firmas: 100px de altura (line + 4 campos × 15px + márgenes)
        int signaturesHeight = 100;
        int signaturesY      = currentY + 20;
        String repositionedSignatures = repositionSignatures(signaturesFields, signaturesY);
        currentY = signaturesY + signaturesHeight;

        return """
    <summary>
        <band height="%d" splitType="Stretch">
            %s
            %s
        </band>
    </summary>
    """.formatted(currentY, content.toString(), repositionedSignatures);
    }

    /**
     * Convierte una tabla HTML a una versión simplificada compatible
     * con el motor HTML de Jasper (que soporta un subset básico de HTML).
     *
     * Jasper soporta: <table>, <tr>, <td>, <th> con atributos básicos de estilo.
     */
    private String convertTableToJasperHtml(String tableHtml) {
        List<List<String>> rows = tableParser.parseTable(tableHtml);
        if (rows.isEmpty()) return "";

        StringBuilder sb = new StringBuilder();
        sb.append("<table border=\"1\" cellpadding=\"3\" cellspacing=\"0\" "
                + "style=\"border-collapse:collapse;width:100%;margin:6px 0;\">");

        for (int r = 0; r < rows.size(); r++) {
            List<String> cells = rows.get(r);
            boolean isHeader = (r == 0);

            if (isHeader) {
                sb.append("<tr style=\"background-color:#E8E8E8;\">");
            } else {
                sb.append("<tr>");
            }

            for (String cell : cells) {
                String tag = isHeader ? "th" : "td";
                String style = "border:1px solid #CCCCCC;padding:3px;font-size:9pt;";
                if (isHeader) style += "font-weight:bold;";
                sb.append("<").append(tag)
                        .append(" style=\"").append(style).append("\">")
                        .append(cell)
                        .append("</").append(tag).append(">");
            }

            sb.append("</tr>");
        }

        sb.append("</table>");
        return sb.toString();
    }

    // buildTableFrame ahora incluye stretchType para que Float lo respete
    private String buildTableFrame(String tableHtml, int yOffset) {
        List<List<String>> rows = tableParser.parseTable(tableHtml);
        if (rows.isEmpty()) return "";

        int totalWidth  = 515;
        int colCount    = rows.stream().mapToInt(List::size).max().orElse(1);
        int colWidth    = totalWidth / colCount;
        int rowHeight   = 20;
        int frameHeight = rows.size() * rowHeight + 10;

        StringBuilder elements = new StringBuilder();

        for (int r = 0; r < rows.size(); r++) {
            List<String> cells   = rows.get(r);
            int y                = r * rowHeight;
            boolean isHeader     = (r == 0);

            if (isHeader) {
                elements.append("""
            <rectangle>
                <reportElement x="0" y="%d" width="%d" height="%d"
                    backcolor="#E8E8E8" uuid="%s"/>
                <graphicElement>
                    <pen lineWidth="0.5" lineColor="#AAAAAA"/>
                </graphicElement>
            </rectangle>
            """.formatted(y, totalWidth, rowHeight, java.util.UUID.randomUUID()));
            }

            for (int c = 0; c < cells.size(); c++) {
                int x     = c * colWidth;
                int width = (c == colCount - 1) ? totalWidth - x : colWidth;
                String cellText = cells.get(c);

                // Borde de celda
                elements.append("""
            <rectangle>
                <reportElement x="%d" y="%d" width="%d" height="%d" uuid="%s"/>
                <graphicElement>
                    <pen lineWidth="0.5" lineColor="#CCCCCC"/>
                </graphicElement>
            </rectangle>
            """.formatted(x, y, width, rowHeight, java.util.UUID.randomUUID()));

                boolean hasVariable = cellText.contains("{{");

                if (hasVariable) {
                    // Celda con variables → textField con expresión Jasper
                    String expr = convertMarkersToJasperExpressions(cellText);
                    elements.append("""
                <textField isStretchWithOverflow="true" isBlankWhenNull="true">
                    <reportElement x="%d" y="%d" width="%d" height="%d" uuid="%s"/>
                    <textElement textAlignment="Left" verticalAlignment="Middle">
                        <font fontName="SansSerif" size="9" isBold="%s"/>
                    </textElement>
                    <textFieldExpression><![CDATA[%s]]></textFieldExpression>
                </textField>
                """.formatted(
                            x + 3, y, width - 6, rowHeight,
                            java.util.UUID.randomUUID(),
                            isHeader ? "true" : "false",
                            expr));
                } else {
                    // Celda sin variables → staticText normal
                    String escaped = cellText
                            .replace("&", "&amp;")
                            .replace("<", "&lt;")
                            .replace(">", "&gt;")
                            .replace("]]>", "]]&gt;");
                    elements.append("""
                <staticText>
                    <reportElement x="%d" y="%d" width="%d" height="%d" uuid="%s"/>
                    <textElement textAlignment="Left" verticalAlignment="Middle">
                        <font fontName="SansSerif" size="9" isBold="%s"/>
                    </textElement>
                    <text><![CDATA[%s]]></text>
                </staticText>
                """.formatted(
                            x + 3, y, width - 6, rowHeight,
                            java.util.UUID.randomUUID(),
                            isHeader ? "true" : "false",
                            escaped));
                }
            }
        }

        return """
    <frame>
        <reportElement x="0" y="%d" width="515" height="%d" uuid="%s"/>
        %s
    </frame>
    """.formatted(yOffset, frameHeight, java.util.UUID.randomUUID(), elements.toString());
    }

    private String repositionSignatures(String signaturesFields, int yOffset) {
        if (signaturesFields == null || signaturesFields.isEmpty()) return "";
        java.util.regex.Pattern p = java.util.regex.Pattern.compile("y=\"(\\d+)\"");
        java.util.regex.Matcher m = p.matcher(signaturesFields);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            int newY = Integer.parseInt(m.group(1)) + yOffset;
            m.appendReplacement(sb, "y=\"" + newY + "\"");
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private int estimateTableHeight(String tableHtml) {
        List<List<String>> rows = tableParser.parseTable(tableHtml);
        return rows.isEmpty() ? 0 : rows.size() * 20 + 10;
    }

    /**
     * Convierte una tabla HTML en un {@code <frame>} nativo de Jasper.
     *
     * <p>El frame actúa como contenedor aislado: las coordenadas Y de sus hijos
     * son relativas al frame, no al band. Al usar {@code positionType="Float"},
     * Jasper apila este frame justo debajo del frame anterior.</p>
     *
     * <ul>
     *   <li>Primera fila: fondo gris {@code #E8E8E8} y fuente en negrita</li>
     *   <li>Última columna: ocupa el espacio restante para evitar gaps</li>
     *   <li>Cada celda: borde {@code 0.5px #CCCCCC} y padding de 3px</li>
     * </ul>
     */
    /**
     * @param yOffset  Coordenada Y absoluta dentro del band donde inicia este frame.
     */
    private String buildTableElements(String html, int yOffset, int height) {

        List<List<String>> rows = tableParser.parseTable(html);

        StringBuilder cells = new StringBuilder();

        int y = 0;
        int rowHeight = 20;
        int colWidth = 515 / (rows.isEmpty() ? 1 : rows.get(0).size());

        for (List<String> row : rows) {

            int x = 0;

            for (String cell : row) {

                cells.append("""
                <staticText>
                    <reportElement x="%d" y="%d" width="%d" height="%d"
                        mode="Opaque" backcolor="#FFFFFF"/>
                    <box>
                        <pen lineWidth="0.5"/>
                    </box>
                    <textElement textAlignment="Center" verticalAlignment="Middle">
                        <font size="9"/>
                    </textElement>
                    <text><![CDATA[%s]]></text>
                </staticText>
            """.formatted(x, y, colWidth, rowHeight, cell));

                x += colWidth;
            }

            y += rowHeight;
        }

        return """
        <frame>
            <reportElement x="0" y="%d" width="515" height="%d"
                positionType="Float"/>
            %s
        </frame>
    """.formatted(yOffset, height, cells.toString());
    }
    // ══════════════════════════════════════════════════════════════════
    // PARÁMETROS
    // ══════════════════════════════════════════════════════════════════

    /**
     * Genera los bloques {@code <parameter>} para todas las variables de la plantilla,
     * incluyendo las referenciadas en los bloques de firma.
     */
    private String buildParameters(List<TemplateVariable> variables,
                                   List<TemplateSignature> signatures) {

        java.util.Set<String> declared = new java.util.HashSet<>();
        StringBuilder sb = new StringBuilder();

        for (TemplateVariable v : variables) {
            declared.add(v.getVarKey());
            sb.append("""
            <parameter name="%s" class="java.lang.String">
                <defaultValueExpression><![CDATA["[%s]"]]></defaultValueExpression>
            </parameter>
            """.formatted(v.getVarKey(), v.getLabel()));
        }

        if (signatures != null) {
            for (TemplateSignature sig : signatures) {
                addSignatureParam(sig.getNameVariable(),     declared, sb);
                addSignatureParam(sig.getIdVariable(),       declared, sb);
                addSignatureParam(sig.getPositionVariable(), declared, sb);
            }
        }

        return sb.toString();
    }

    /**
     * Agrega un {@code <parameter>} para la variable de firma si no fue declarada aún.
     */
    private void addSignatureParam(String marker,
                                   java.util.Set<String> declared,
                                   StringBuilder sb) {
        String key = extractVarKey(marker);
        if (key == null || declared.contains(key)) return;
        declared.add(key);
        sb.append("""
        <parameter name="%s" class="java.lang.String">
            <defaultValueExpression><![CDATA[""]]></defaultValueExpression>
        </parameter>
        """.formatted(key));
    }

    // ══════════════════════════════════════════════════════════════════
    // CONVERSIÓN DE MARCADORES {{var}} A EXPRESIONES JASPER $P{var}
    // ══════════════════════════════════════════════════════════════════

    /**
     * Convierte los marcadores {@code {{varKey}}} a expresiones Jasper
     * {@code " + $P{varKey} + "} concatenadas dentro del CDATA HTML.
     */
    private String convertMarkersToJasperExpressions(String html) {
        if (html == null || html.isEmpty()) return "\"\"";

        // 1. Normalizar tags semánticos a equivalentes HTML básicos
        String normalized = html
                .replace("&nbsp;", " ")
                .replace("<strong>", "<b>")
                .replace("</strong>", "</b>")
                .replace("<em>", "<i>")
                .replace("</em>", "</i>");

        // 2. Mapear clases de Quill a estilos inline que Jasper entiende
        normalized = normalized
                .replaceAll("<p[^>]*class=\"[^\"]*ql-align-justify[^\"]*\"[^>]*>",
                        "<p style=\"text-align:justify;margin:4px 0;padding:0;\">")
                .replaceAll("<p[^>]*class=\"[^\"]*ql-indent-(\\d+)[^\"]*\"[^>]*>",
                        "<p style=\"text-align:justify;margin:4px 0;padding:0;margin-left:$1em;\">")
                .replaceAll("<p[^>]*>",
                        "<p style=\"margin:4px 0;padding:0;\">")
                .replaceAll("<br\\s*/?>", "<br/>");

        // 3. Aplanar a una sola línea
        String singleLine = normalized
                .replace("\r\n", " ")
                .replace("\n", " ")
                .replace("\r", " ");

        // 4. Marcar variables dentro de negrita e itálica
        singleLine = singleLine.replaceAll(
                "<b>\\{\\{(\\w+)\\}\\}</b>",
                "__BOLD__$1__ENDBOLD__"
        );
        singleLine = singleLine.replaceAll(
                "<i>\\{\\{(\\w+)\\}\\}</i>",
                "__ITALIC__$1__ENDITALIC__"
        );

        // 5. Escapar comillas y backslashes para la expresión Jasper
        String escaped = singleLine
                .replace("\\", "\\\\")
                .replace("\"", "\\\"");

        // 6. Expandir marcadores BOLD
        java.util.regex.Pattern boldPattern =
                java.util.regex.Pattern.compile("__BOLD__(\\w+)__ENDBOLD__");
        java.util.regex.Matcher boldMatcher = boldPattern.matcher(escaped);
        StringBuffer boldResult = new StringBuffer();
        while (boldMatcher.find()) {
            String varKey = boldMatcher.group(1);
            boldMatcher.appendReplacement(
                    boldResult,
                    java.util.regex.Matcher.quoteReplacement(
                            "\" + \"<b>\" + $P{" + varKey + "} + \"</b>\" + \""
                    )
            );
        }
        boldMatcher.appendTail(boldResult);

        // 7. Expandir marcadores ITALIC
        java.util.regex.Pattern italicPattern =
                java.util.regex.Pattern.compile("__ITALIC__(\\w+)__ENDITALIC__");
        java.util.regex.Matcher italicMatcher = italicPattern.matcher(boldResult.toString());
        StringBuffer italicResult = new StringBuffer();
        while (italicMatcher.find()) {
            String varKey = italicMatcher.group(1);
            italicMatcher.appendReplacement(
                    italicResult,
                    java.util.regex.Matcher.quoteReplacement(
                            "\" + \"<i>\" + $P{" + varKey + "} + \"</i>\" + \""
                    )
            );
        }
        italicMatcher.appendTail(italicResult);

        // 8. Expandir variables normales sin formato
        java.util.regex.Pattern pattern =
                java.util.regex.Pattern.compile("\\{\\{(\\w+)\\}\\}");
        java.util.regex.Matcher matcher = pattern.matcher(italicResult.toString());

        StringBuilder result = new StringBuilder("\"");
        while (matcher.find()) {
            String varKey = matcher.group(1);
            matcher.appendReplacement(
                    result,
                    java.util.regex.Matcher.quoteReplacement(
                            "\" + $P{" + varKey + "} + \""
                    )
            );
        }
        matcher.appendTail(result);
        result.append("\"");

        return result.toString();
    }

    // ══════════════════════════════════════════════════════════════════
    // FIRMAS
    // ══════════════════════════════════════════════════════════════════

    /**
     * Construye los elementos nativos Jasper para el bloque de firmas.
     */
    private String buildSignaturesFields(List<TemplateSignature> signatures) {
        if (signatures == null || signatures.isEmpty()) return "";

        StringBuilder sb = new StringBuilder();
        int totalWidth = 515;
        int colWidth   = totalWidth / Math.max(signatures.size(), 1);
        int yBase      = 10;

        for (int i = 0; i < signatures.size(); i++) {
            TemplateSignature sig = signatures.get(i);
            int x = i * colWidth;

            String nameKey     = extractVarKey(sig.getNameVariable());
            String idKey       = extractVarKey(sig.getIdVariable());
            String positionKey = extractVarKey(sig.getPositionVariable());

            sb.append("""
            <line>
                <reportElement x="%d" y="%d" width="%d" height="1" uuid="%s"/>
            </line>
            """.formatted(x + 10, yBase, colWidth - 20, java.util.UUID.randomUUID()));

            sb.append("""
            <staticText>
                <reportElement x="%d" y="%d" width="%d" height="15" uuid="%s"/>
                <textElement textAlignment="Center">
                    <font fontName="SansSerif" size="9" isBold="true"/>
                </textElement>
                <text><![CDATA[%s]]></text>
            </staticText>
            """.formatted(x, yBase + 5, colWidth,
                    java.util.UUID.randomUUID(), sig.getRoleLabel()));

            if (nameKey != null) {
                sb.append("""
                <textField isBlankWhenNull="true">
                    <reportElement x="%d" y="%d" width="%d" height="15" uuid="%s"/>
                    <textElement textAlignment="Center">
                        <font fontName="SansSerif" size="9"/>
                    </textElement>
                    <textFieldExpression><![CDATA[$P{%s}]]></textFieldExpression>
                </textField>
                """.formatted(x, yBase + 22, colWidth,
                        java.util.UUID.randomUUID(), nameKey));
            }

            if (idKey != null) {
                sb.append("""
                <textField isBlankWhenNull="true">
                    <reportElement x="%d" y="%d" width="%d" height="15" uuid="%s"/>
                    <textElement textAlignment="Center">
                        <font fontName="SansSerif" size="9"/>
                    </textElement>
                    <textFieldExpression><![CDATA["C.C. " + $P{%s}]]></textFieldExpression>
                </textField>
                """.formatted(x, yBase + 39, colWidth,
                        java.util.UUID.randomUUID(), idKey));
            }

            if (positionKey != null) {
                sb.append("""
                <textField isBlankWhenNull="true">
                    <reportElement x="%d" y="%d" width="%d" height="15" uuid="%s"/>
                    <textElement textAlignment="Center">
                        <font fontName="SansSerif" size="9" isItalic="true"/>
                    </textElement>
                    <textFieldExpression><![CDATA[$P{%s}]]></textFieldExpression>
                </textField>
                """.formatted(x, yBase + 56, colWidth,
                        java.util.UUID.randomUUID(), positionKey));
            }
        }

        return sb.toString();
    }

    // ══════════════════════════════════════════════════════════════════
    // HEADER
    // ══════════════════════════════════════════════════════════════════

    /**
     * Genera los parámetros Jasper para el encabezado del documento.
     */
    private String buildHeaderParameters() {
        return """
            <parameter name="headerTitle" class="java.lang.String">
                <defaultValueExpression><![CDATA[""]]></defaultValueExpression>
            </parameter>
            <parameter name="headerLogoBase64" class="java.lang.String">
                <defaultValueExpression><![CDATA[""]]></defaultValueExpression>
            </parameter>
            <parameter name="headerLogoWidth" class="java.lang.Integer">
                <defaultValueExpression><![CDATA[120]]></defaultValueExpression>
            </parameter>
            <parameter name="headerLogoHeight" class="java.lang.Integer">
                <defaultValueExpression><![CDATA[50]]></defaultValueExpression>
            </parameter>
            <parameter name="headerShowDivider" class="java.lang.Boolean">
                <defaultValueExpression><![CDATA[true]]></defaultValueExpression>
            </parameter>
            """;
    }

    /**
     * Construye la banda {@code pageHeader} que se repite en cada página del PDF.
     */
    private String buildPageHeader(TemplateHeader header) {
        if (header == null || (isBlank(header.getTitle()) && isBlank(header.getLogoUrl()))) {
            return """
            <pageHeader>
                <band height="0"/>
            </pageHeader>
            """;
        }

        int bandHeight = 70;
        StringBuilder sb = new StringBuilder();

        sb.append("""
        <pageHeader>
            <band height="%d" splitType="Stretch">
        """.formatted(bandHeight));

        sb.append("""
                <image scaleImage="RetainShape" onErrorType="Blank">
                    <reportElement x="0" y="5" width="120" height="50" uuid="%s">
                        <printWhenExpression><![CDATA[$P{headerLogoBase64} != null && !$P{headerLogoBase64}.isEmpty()]]></printWhenExpression>
                    </reportElement>
                    <imageExpression><![CDATA[
                        $P{headerLogoBase64} != null && $P{headerLogoBase64}.startsWith("data:")
                            ? new java.io.ByteArrayInputStream(
                                java.util.Base64.getDecoder().decode(
                                    $P{headerLogoBase64}.substring($P{headerLogoBase64}.indexOf(",") + 1)
                                )
                              )
                            : ($P{headerLogoBase64} != null && !$P{headerLogoBase64}.isEmpty()
                                ? $P{headerLogoBase64}
                                : null)
                    ]]></imageExpression>
                </image>
        """.formatted(java.util.UUID.randomUUID()));

        sb.append("""
                <textField isBlankWhenNull="true">
                    <reportElement x="0" y="50" width="515" height="15" uuid="%s">
                        <printWhenExpression><![CDATA[$P{headerTitle} != null && !$P{headerTitle}.isEmpty()]]></printWhenExpression>
                    </reportElement>
                    <textElement textAlignment="Center" verticalAlignment="Middle">
                        <font fontName="Monospaced" size="11" isBold="true"/>
                    </textElement>
                    <textFieldExpression><![CDATA[$P{headerTitle}]]></textFieldExpression>
                </textField>
        """.formatted(java.util.UUID.randomUUID()));

        sb.append("""
                <line>
                    <reportElement x="0" y="%d" width="515" height="1" forecolor="#CCCCCC" uuid="%s">
                        <printWhenExpression><![CDATA[$P{headerShowDivider} != null && $P{headerShowDivider}]]></printWhenExpression>
                    </reportElement>
                </line>
        """.formatted(bandHeight - 3, java.util.UUID.randomUUID()));

        sb.append("""
            </band>
        </pageHeader>
        """);

        return sb.toString();
    }

    // ══════════════════════════════════════════════════════════════════
    // UTILIDADES
    // ══════════════════════════════════════════════════════════════════

    /**
     * Extrae el varKey de un marcador {@code {{varKey}}}.
     * Retorna {@code null} si el marker no tiene formato de variable.
     */
    private String extractVarKey(String marker) {
        if (marker == null || marker.isEmpty()) return null;
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile("\\{\\{(\\w+)\\}\\}").matcher(marker);
        return m.find() ? m.group(1) : null;
    }

    /**
     * Verifica si un string está vacío o es null.
     */
    private boolean isBlank(String str) {
        return str == null || str.trim().isEmpty();
    }
}