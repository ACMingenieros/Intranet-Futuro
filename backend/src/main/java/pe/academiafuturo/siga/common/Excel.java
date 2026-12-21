package pe.academiafuturo.siga.common;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** Lectura de XLSX/CSV y escritura de libros XLSX. */
public final class Excel {
    private static final int MAX_FILAS = 5000;
    private static final int MAX_COLUMNAS = 80;

    private Excel() {
    }

    public static List<List<String>> leer(byte[] bytes) {
        if (bytes.length == 0) throw ApiException.bad("El archivo está vacío");
        if (bytes.length > 2 && bytes[0] == 'P' && bytes[1] == 'K') return leerXlsx(bytes);
        if (bytes.length > 4 && (bytes[0] & 0xff) == 0xD0 && (bytes[1] & 0xff) == 0xCF)
            throw ApiException.bad("El formato .xls antiguo no se admite. Guarda el archivo como .xlsx o CSV.");
        return leerTexto(decodificar(bytes));
    }

    private static List<List<String>> leerXlsx(byte[] bytes) {
        try (Workbook book = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = book.getSheetAt(0);
            DataFormatter format = new DataFormatter(Locale.US);
            format.setUseCachedValuesForFormulaCells(true);
            List<List<String>> rows = new ArrayList<>();
            for (Row row : sheet) {
                List<String> values = new ArrayList<>();
                int last = Math.min(row.getLastCellNum(), MAX_COLUMNAS);
                for (int i = 0; i < last; i++) {
                    Cell cell = row.getCell(i);
                    if (cell == null) {
                        values.add("");
                    } else if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
                        values.add(cell.getLocalDateTimeCellValue().toLocalDate().toString());
                    } else {
                        values.add(format.formatCellValue(cell).trim());
                    }
                }
                agregar(rows, values);
            }
            return rows;
        } catch (ApiException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw ApiException.bad("No se pudo leer el archivo Excel. Verifica que sea un .xlsx válido.");
        }
    }

    private static String decodificar(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            // CSV guardado por Excel en Windows
            return new String(bytes, Charset.forName("windows-1252"));
        }
    }

    private static List<List<String>> leerTexto(String text) {
        if (text.startsWith("﻿")) text = text.substring(1);
        String first = text.lines().findFirst().orElse("");
        char sep = first.indexOf('\t') >= 0 ? '\t'
                : first.chars().filter(c -> c == ';').count() >= first.chars().filter(c -> c == ',').count() ? ';' : ',';
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    cell.append(c);
                }
            } else if (c == '"' && cell.isEmpty()) {
                quoted = true;
            } else if (c == sep) {
                row.add(cell.toString().trim());
                cell.setLength(0);
            } else if (c == '\n') {
                row.add(cell.toString().trim());
                cell.setLength(0);
                agregar(rows, row);
                row = new ArrayList<>();
            } else if (c != '\r') {
                cell.append(c);
            }
        }
        row.add(cell.toString().trim());
        agregar(rows, row);
        return rows;
    }

    private static void agregar(List<List<String>> rows, List<String> row) {
        if (row.stream().allMatch(String::isBlank)) return;
        if (row.size() > MAX_COLUMNAS) throw ApiException.bad("El archivo tiene demasiadas columnas");
        if (rows.size() >= MAX_FILAS) throw ApiException.bad("El archivo supera las " + MAX_FILAS + " filas");
        rows.add(row);
    }

    /** Libro XLSX. Los textos se escriben como texto: nunca se interpretan como fórmulas. */
    public static final class Libro {
        private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        private final Workbook book;
        private final CellStyle header;
        private final CellStyle date;
        private final CellStyle text;

        public Libro() {
            this(new XSSFWorkbook());
        }

        /** Para exportaciones: guarda las filas ya escritas en un archivo temporal, así no agota la memoria del servidor. */
        public static Libro grande() {
            return new Libro(new SXSSFWorkbook(new XSSFWorkbook(), 200, true));
        }

        private Libro(Workbook book) {
            this.book = book;
            Font bold = book.createFont();
            bold.setBold(true);
            header = book.createCellStyle();
            header.setFont(bold);
            header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            date = book.createCellStyle();
            date.setDataFormat(book.createDataFormat().getFormat("dd/mm/yyyy"));
            text = book.createCellStyle();
            text.setDataFormat(book.createDataFormat().getFormat("@"));
        }

        /** Hoja a partir de filas con las mismas claves; los títulos son las claves. */
        public Libro hoja(String name, List<Map<String, Object>> rows) {
            List<String> titles = rows.isEmpty() ? List.of("Sin registros") : new ArrayList<>(rows.getFirst().keySet());
            return hoja(name, titles, rows.stream().map(r -> (List<Object>) new ArrayList<>(r.values())).toList());
        }

        /** Igual que la anterior, pero recibe las filas de a una mientras se leen de la base. */
        public Libro hoja(String name, Consumer<Consumer<Map<String, Object>>> consulta) {
            Sheet sheet = book.createSheet(name);
            int[] rows = {0, 0};
            consulta.accept(values -> {
                if (rows[0] == 0) {
                    titulos(sheet, new ArrayList<>(values.keySet()));
                    rows[1] = values.size();
                }
                Row row = sheet.createRow(++rows[0]);
                int i = 0;
                for (Object value : values.values()) escribir(row.createCell(i++), value);
            });
            if (rows[0] == 0) titulos(sheet, List.of("Sin registros"));
            sheet.createFreezePane(0, 1);
            if (rows[0] > 0) sheet.setAutoFilter(new CellRangeAddress(0, rows[0], 0, rows[1] - 1));
            return this;
        }

        private void titulos(Sheet sheet, List<String> titles) {
            Row head = sheet.createRow(0);
            for (int i = 0; i < titles.size(); i++) {
                Cell cell = head.createCell(i);
                cell.setCellValue(titles.get(i));
                cell.setCellStyle(header);
                sheet.setColumnWidth(i, Math.min(50, Math.max(12, titles.get(i).length() + 4)) * 256);
            }
        }

        public Libro hoja(String name, List<String> titles, List<List<Object>> rows) {
            Sheet sheet = book.createSheet(name);
            titulos(sheet, titles);
            int index = 1;
            for (List<Object> values : rows) {
                Row row = sheet.createRow(index++);
                for (int i = 0; i < values.size(); i++) escribir(row.createCell(i), values.get(i));
            }
            sheet.createFreezePane(0, 1);
            if (!rows.isEmpty()) sheet.setAutoFilter(new CellRangeAddress(0, rows.size(), 0, titles.size() - 1));
            return this;
        }

        public Libro columnaTexto(int sheet, int column) {
            book.getSheetAt(sheet).setDefaultColumnStyle(column, text);
            for (Row row : book.getSheetAt(sheet)) {
                if (row.getRowNum() > 0 && row.getCell(column) != null) row.getCell(column).setCellStyle(text);
            }
            return this;
        }

        public Libro ancho(int sheet, int column, int chars) {
            book.getSheetAt(sheet).setColumnWidth(column, chars * 256);
            return this;
        }

        /** Lista desplegable en un rango de celdas. */
        public Libro opciones(int sheet, int firstRow, int lastRow, int firstCol, int lastCol, String... values) {
            Sheet target = book.getSheetAt(sheet);
            DataValidationHelper helper = target.getDataValidationHelper();
            DataValidation validation = helper.createValidation(lista(helper, values),
                    new CellRangeAddressList(firstRow, lastRow, firstCol, lastCol));
            validation.setShowErrorBox(true);
            target.addValidationData(validation);
            return this;
        }

        /** Excel no admite más de 255 caracteres en una lista escrita a mano: si pasa, las opciones van en otra hoja. */
        private DataValidationConstraint lista(DataValidationHelper helper, String... values) {
            if (String.join(",", values).length() <= 255) return helper.createExplicitListConstraint(values);
            Sheet options = book.createSheet("Opciones " + book.getNumberOfSheets());
            options.setColumnWidth(0, 40 * 256);
            for (int i = 0; i < values.length; i++) options.createRow(i).createCell(0).setCellValue(values[i]);
            return helper.createFormulaListConstraint("'" + options.getSheetName() + "'!$A$1:$A$" + values.length);
        }

        private void escribir(Cell cell, Object value) {
            switch (value) {
                case null -> cell.setBlank();
                case BigDecimal n -> cell.setCellValue(n.doubleValue());
                case Number n -> cell.setCellValue(n.doubleValue());
                case Boolean b -> cell.setCellValue(b ? "Sí" : "No");
                case LocalDate d -> {
                    cell.setCellValue(d);
                    cell.setCellStyle(date);
                }
                case OffsetDateTime d -> cell.setCellValue(FECHA_HORA.format(d));
                default -> {
                    String s = value.toString();
                    cell.setCellValue(s.length() > 32000 ? s.substring(0, 32000) : s);
                }
            }
        }

        public byte[] bytes() {
            try (book; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                book.write(out);
                return out.toByteArray();
            } catch (IOException e) {
                throw new IllegalStateException("No se pudo generar el Excel", e);
            }
        }
    }
}
