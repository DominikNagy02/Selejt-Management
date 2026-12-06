package hu.unideb.inf.backend.service.report;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import hu.unideb.inf.backend.service.facade.dto.InventoryViewDto;
import hu.unideb.inf.core.dto.InventorySummaryItemDto;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

@Service
public class InventoryPdfExportService {

    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final Color HEADER_BG = new Color(30, 34, 39);
    private static final Color SUBHEADER_BG = new Color(241, 243, 245);
    private static final Color ALERT_TEXT = new Color(180, 35, 24);
    private static final Color OK_TEXT = new Color(25, 135, 84);
    private static final Color MUTED_TEXT = new Color(108, 117, 125);
    private static final Color BORDER_COLOR = new Color(210, 214, 220);

    private final Clock clock;

    public InventoryPdfExportService(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public String buildFilename(String prefix) {
        return prefix + "-" + LocalDate.now(clock) + ".pdf";
    }

    public byte[] exportInventorySummary(List<InventorySummaryItemDto> items) {
        List<InventorySummaryItemDto> safeItems = items != null ? items : List.of();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 36, 36, 36, 36);
        PdfWriter.getInstance(document, output);
        document.open();

        addHeader(
                document,
                "Smart WMS - Leltárkimutatás (Készletösszesítő)",
                "Generálva: " + ZonedDateTime.now(clock).format(TIMESTAMP_FORMAT)
                        + "  |  Termékek száma: " + safeItems.size()
        );

        PdfPTable table = new PdfPTable(new float[]{1.8f, 3.2f, 1.1f, 1.1f, 1.1f, 1.1f, 1.3f});
        table.setWidthPercentage(100);
        table.setSpacingBefore(10f);

        addHeaderCells(table, "SKU", "Termék megnevezése", "Összes", "Foglalt", "Elérhető", "Min. szint", "Állapot");

        Font bodyFont = createFont(9f, Font.NORMAL, Color.BLACK);
        Font boldFont = createFont(9f, Font.BOLD, Color.BLACK);
        Font alertFont = createFont(9f, Font.BOLD, ALERT_TEXT);
        Font okFont = createFont(9f, Font.BOLD, OK_TEXT);

        if (safeItems.isEmpty()) {
            addEmptyRow(table, 7, "Nincs megjeleníthető készlettétel.");
        } else {
            int totalQty = 0;
            int totalReserved = 0;
            int totalAvailable = 0;
            for (InventorySummaryItemDto item : safeItems) {
                totalQty += item.totalQuantity();
                totalReserved += item.reservedQuantity();
                totalAvailable += item.availableQuantity();

                addDataCell(table, item.productSku(), boldFont, Element.ALIGN_LEFT);
                addDataCell(table, item.productName(), bodyFont, Element.ALIGN_LEFT);
                addDataCell(table, String.valueOf(item.totalQuantity()), bodyFont, Element.ALIGN_RIGHT);
                addDataCell(table, String.valueOf(item.reservedQuantity()), bodyFont, Element.ALIGN_RIGHT);
                addDataCell(table, String.valueOf(item.availableQuantity()), boldFont, Element.ALIGN_RIGHT);
                addDataCell(table, String.valueOf(item.minStockLevel()), bodyFont, Element.ALIGN_RIGHT);
                addDataCell(
                        table,
                        item.belowMinimum() ? "KRITIKUS" : "OK",
                        item.belowMinimum() ? alertFont : okFont,
                        Element.ALIGN_CENTER
                );
            }
            addSummaryFooterCell(table, "Összesen", 2, Element.ALIGN_LEFT);
            addSummaryFooterCell(table, String.valueOf(totalQty), 1, Element.ALIGN_RIGHT);
            addSummaryFooterCell(table, String.valueOf(totalReserved), 1, Element.ALIGN_RIGHT);
            addSummaryFooterCell(table, String.valueOf(totalAvailable), 1, Element.ALIGN_RIGHT);
            addSummaryFooterCell(table, "", 2, Element.ALIGN_CENTER);
        }

        document.add(table);
        document.close();
        return output.toByteArray();
    }

    public byte[] exportInventoryItems(List<InventoryViewDto> items) {
        List<InventoryViewDto> safeItems = items != null ? items : List.of();
        LocalDate today = LocalDate.now(clock);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 28, 28, 28, 28);
        PdfWriter.getInstance(document, output);
        document.open();

        int totalQuantity = safeItems.stream().mapToInt(InventoryViewDto::quantity).sum();
        int totalReserved = safeItems.stream().mapToInt(InventoryViewDto::reservedQuantity).sum();
        addHeader(
                document,
                "Smart WMS - Részletes Leltárív",
                "Generálva: " + ZonedDateTime.now(clock).format(TIMESTAMP_FORMAT)
                        + "  |  Tételek: " + safeItems.size()
                        + "  |  Rendszer készlet: " + totalQuantity + " db"
                        + "  |  Lefoglalt: " + totalReserved + " db"
        );

        PdfPTable table = new PdfPTable(new float[]{1.4f, 1.2f, 1.4f, 2.5f, 1.6f, 1.4f, 1.0f, 1.0f, 1.2f, 1.8f});
        table.setWidthPercentage(100);
        table.setSpacingBefore(10f);

        addHeaderCells(
                table,
                "Polc / Szint", "Zóna", "SKU", "Termék", "Sarzs (Lot)",
                "Lejárat", "Rendszer", "Foglalt", "Tényleges", "Megjegyzés"
        );

        Font bodyFont = createFont(8.5f, Font.NORMAL, Color.BLACK);
        Font boldFont = createFont(8.5f, Font.BOLD, Color.BLACK);
        Font alertFont = createFont(8.5f, Font.BOLD, ALERT_TEXT);

        if (safeItems.isEmpty()) {
            addEmptyRow(table, 10, "Nincs megjeleníthető készlettétel a leltáríven.");
        } else {
            for (InventoryViewDto item : safeItems) {
                String shelfTier = item.shelfCode() + " / Sz." + item.tierLevel();
                String zone = item.zoneCode() != null ? item.zoneCode() : "-";
                String expiryText = item.expirationDate() != null ? item.expirationDate().toString() : "-";
                Font expiryFont = item.isExpired(today) ? alertFont : bodyFont;

                addDataCell(table, shelfTier, boldFont, Element.ALIGN_LEFT);
                addDataCell(table, zone, bodyFont, Element.ALIGN_LEFT);
                addDataCell(table, item.productSku(), boldFont, Element.ALIGN_LEFT);
                addDataCell(table, item.productName(), bodyFont, Element.ALIGN_LEFT);
                addDataCell(table, item.batchNumber(), bodyFont, Element.ALIGN_LEFT);
                addDataCell(table, expiryText, expiryFont, Element.ALIGN_CENTER);
                addDataCell(table, String.valueOf(item.quantity()), boldFont, Element.ALIGN_RIGHT);
                addDataCell(table, String.valueOf(item.reservedQuantity()), bodyFont, Element.ALIGN_RIGHT);
                addDataCell(table, "", bodyFont, Element.ALIGN_CENTER);
                addDataCell(table, "", bodyFont, Element.ALIGN_LEFT);
            }
        }

        document.add(table);

        Paragraph signature = new Paragraph(
                "\nLeltározást végezte: ____________________________     "
                        + "Ellenőrizte (Raktárvezető): ____________________________     "
                        + "Dátum: " + today,
                createFont(9f, Font.NORMAL, MUTED_TEXT)
        );
        signature.setSpacingBefore(16f);
        document.add(signature);

        document.close();
        return output.toByteArray();
    }

    private void addHeader(Document document, String titleText, String subtitleText) {
        Paragraph title = new Paragraph(titleText, createFont(15f, Font.BOLD, HEADER_BG));
        title.setSpacingAfter(4f);
        document.add(title);

        Paragraph subtitle = new Paragraph(subtitleText, createFont(9.5f, Font.NORMAL, MUTED_TEXT));
        subtitle.setSpacingAfter(6f);
        document.add(subtitle);
    }

    private void addHeaderCells(PdfPTable table, String... headers) {
        Font headerFont = createFont(9f, Font.BOLD, Color.WHITE);
        for (String header : headers) {
            PdfPCell cell = new PdfPCell(new Phrase(header, headerFont));
            cell.setBackgroundColor(HEADER_BG);
            cell.setBorderColor(HEADER_BG);
            cell.setPadding(6f);
            cell.setHorizontalAlignment(Element.ALIGN_LEFT);
            table.addCell(cell);
        }
    }

    private void addDataCell(PdfPTable table, String text, Font font, int alignment) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "", font));
        cell.setBorderColor(BORDER_COLOR);
        cell.setPadding(5f);
        cell.setHorizontalAlignment(alignment);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        table.addCell(cell);
    }

    private void addSummaryFooterCell(PdfPTable table, String text, int colspan, int alignment) {
        PdfPCell cell = new PdfPCell(new Phrase(text, createFont(9f, Font.BOLD, Color.BLACK)));
        cell.setColspan(colspan);
        cell.setBackgroundColor(SUBHEADER_BG);
        cell.setBorderColor(BORDER_COLOR);
        cell.setPadding(6f);
        cell.setHorizontalAlignment(alignment);
        table.addCell(cell);
    }

    private void addEmptyRow(PdfPTable table, int colspan, String message) {
        PdfPCell cell = new PdfPCell(new Phrase(message, createFont(9.5f, Font.ITALIC, MUTED_TEXT)));
        cell.setColspan(colspan);
        cell.setBorderColor(BORDER_COLOR);
        cell.setPadding(12f);
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        table.addCell(cell);
    }

    private Font createFont(float size, int style, Color color) {
        return FontFactory.getFont(FontFactory.HELVETICA, BaseFont.CP1250, BaseFont.NOT_EMBEDDED, size, style, color);
    }
}
