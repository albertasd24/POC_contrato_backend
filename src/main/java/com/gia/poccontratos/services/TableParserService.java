package com.gia.poccontratos.services;

import com.gia.poccontratos.record.HtmlSegment;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class TableParserService {

    /**
     * Divide el HTML en segmentos TEXT y TABLE preservando el orden.
     * Ejemplo: "texto1 <table>...</table> texto2"
     * → [TEXT:"texto1", TABLE:"<table>...", TEXT:"texto2"]
     */
    public List<HtmlSegment> extractSegments(String html) {
        List<HtmlSegment> segments = new ArrayList<>();
        Pattern tablePattern = Pattern.compile(
                "<table[^>]*>.*?</table>",
                Pattern.DOTALL | Pattern.CASE_INSENSITIVE
        );
        Matcher matcher = tablePattern.matcher(html);
        int lastEnd = 0;

        while (matcher.find()) {
            if (matcher.start() > lastEnd) {
                String text = html.substring(lastEnd, matcher.start()).trim();
                if (!text.isEmpty())
                    segments.add(new HtmlSegment(HtmlSegment.Type.TEXT, text));
            }
            segments.add(new HtmlSegment(HtmlSegment.Type.TABLE, matcher.group()));
            lastEnd = matcher.end();
        }

        if (lastEnd < html.length()) {
            String text = html.substring(lastEnd).trim();
            if (!text.isEmpty())
                segments.add(new HtmlSegment(HtmlSegment.Type.TEXT, text));
        }
        return segments;
    }

    /**
     * Parsea <table> HTML → lista de filas, cada fila es lista de celdas.
     * Detecta automáticamente si la primera fila es encabezado (<th>).
     */
    public List<List<String>> parseTable(String tableHtml) {
        List<List<String>> rows = new ArrayList<>();
        Pattern rowPattern = Pattern.compile(
                "<tr[^>]*>(.*?)</tr>",
                Pattern.DOTALL | Pattern.CASE_INSENSITIVE
        );
        Pattern cellPattern = Pattern.compile(
                "<t[dh][^>]*>(.*?)</t[dh]>",
                Pattern.DOTALL | Pattern.CASE_INSENSITIVE
        );

        Matcher rowMatcher = rowPattern.matcher(tableHtml);
        while (rowMatcher.find()) {
            List<String> cells = getCells(cellPattern, rowMatcher);
            if (!cells.isEmpty()) rows.add(cells);
        }
        return rows;
    }

    private static List<String> getCells(Pattern cellPattern, Matcher rowMatcher) {
        List<String> cells = new ArrayList<>();
        Matcher cellMatcher = cellPattern.matcher(rowMatcher.group(1));
        while (cellMatcher.find()) {
            String cellText = cellMatcher.group(1)
                    .replaceAll("<[^>]+>", "")   // quitar tags internos
                    .replace("&nbsp;", " ")
                    .replace("&amp;", "&")
                    .replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .trim();
            cells.add(cellText);
        }
        return cells;
    }

    /**
     * Detecta si la primera fila es encabezado buscando <th> en ella.
     */
    public boolean hasHeader(String tableHtml) {
        Pattern firstRowPattern = Pattern.compile(
                "<tr[^>]*>(.*?)</tr>",
                Pattern.DOTALL | Pattern.CASE_INSENSITIVE
        );
        Matcher m = firstRowPattern.matcher(tableHtml);
        if (m.find()) {
            return m.group(1).toLowerCase().contains("<th");
        }
        return false;
    }

}
