package hu.unideb.inf.backend.service.report;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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

    private static final List<Path> DEFAULT_UNICODE_FONT_CANDIDATES = List.of(
            Path.of("C:\\Windows\\Fonts\\arial.ttf"),
            Path.of("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"),
            Path.of("/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf")
    );

    private final Clock clock;
    private final String unicodeFontPath;

    @Autowired
    public InventoryPdfExportService(Clock clock) {
        this(clock, DEFAULT_UNICODE_FONT_CANDIDATES);
    }

    InventoryPdfExportService(Clock clock, List<Path> fontCandidates) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.unicodeFontPath = findUnicodeFontPath(fontCandidates);
    }

    public String buildFilename(String prefix) {
        return prefix + "-" + LocalDate.now(clock) + ".pdf";
    }

    public byte[] exportInventorySummary(List<InventorySummaryItemDto> items) {
        List<InventorySummaryItemDto> safeItems = items != null ? items : List.of();
        BaseFont unicodeBaseFont = resolveBaseFont();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (Document document = new Document(PageSize.A4, 36, 36, 36, 36)) {
            PdfWriter.getInstance(document, output);
            document.open();

            addHeader(
                    document,
                    unicodeBaseFont,
                    "Smart WMS - Leltárkimutatás (Készletösszesítő)",
                    "Generálva: " + ZonedDateTime.now(clock).format(TIMESTAMP_FORMAT)
                            + "  |  Termékek száma: " + safeItems.size()
            );

            PdfPTable table = new PdfPTable(new float[]{1.8f, 3.2f, 1.1f, 1.1f, 1.1f, 1.1f, 1.3f});
            table.setWidthPercentage(100);
            table.setSpacingBefore(10f);

            addHeaderCells(
                    table,
                    unicodeBaseFont,
                    "SKU", "Termék megnevezése", "Összes", "Foglalt", "Elérhető", "Min. szint", "Állapot"
            );

            Font bodyFont = createFont(unicodeBaseFont, 9f, Font.NORMAL, Color.BLACK);
            Font boldFont = createFont(unicodeBaseFont, 9f, Font.BOLD, Color.BLACK);
            Font alertFont = createFont(unicodeBaseFont, 9f, Font.BOLD, ALERT_TEXT);
            Font okFont = createFont(unicodeBaseFont, 9f, Font.BOLD, OK_TEXT);

            if (safeItems.isEmpty()) {
                addEmptyRow(table, unicodeBaseFont, 7, "Nincs megjeleníthető készlettétel.");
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
                addSummaryFooterCell(table, unicodeBaseFont, "Összesen", 2, Element.ALIGN_LEFT);
                addSummaryFooterCell(table, unicodeBaseFont, String.valueOf(totalQty), 1, Element.ALIGN_RIGHT);
                addSummaryFooterCell(table, unicodeBaseFont, String.valueOf(totalReserved), 1, Element.ALIGN_RIGHT);
                addSummaryFooterCell(table, unicodeBaseFont, String.valueOf(totalAvailable), 1, Element.ALIGN_RIGHT);
                addSummaryFooterCell(table, unicodeBaseFont, "", 2, Element.ALIGN_CENTER);
            }

            document.add(table);
        }
        return output.toByteArray();
    }

    public byte[] exportInventoryItems(List<InventoryViewDto> items) {
        List<InventoryViewDto> safeItems = items != null ? items : List.of();
        LocalDate today = LocalDate.now(clock);
        BaseFont unicodeBaseFont = resolveBaseFont();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (Document document = new Document(PageSize.A4.rotate(), 28, 28, 28, 28)) {
            PdfWriter.getInstance(document, output);
            document.open();

            int totalQuantity = safeItems.stream().mapToInt(InventoryViewDto::quantity).sum();
            int totalReserved = safeItems.stream().mapToInt(InventoryViewDto::reservedQuantity).sum();
            addHeader(
                    document,
                    unicodeBaseFont,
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
                    unicodeBaseFont,
                    "Polc / Szint", "Zóna", "SKU", "Termék", "Sarzs (Lot)",
                    "Lejárat", "Rendszer", "Foglalt", "Tényleges", "Megjegyzés"
            );

            Font bodyFont = createFont(unicodeBaseFont, 8.5f, Font.NORMAL, Color.BLACK);
            Font boldFont = createFont(unicodeBaseFont, 8.5f, Font.BOLD, Color.BLACK);
            Font alertFont = createFont(unicodeBaseFont, 8.5f, Font.BOLD, ALERT_TEXT);

            if (safeItems.isEmpty()) {
                addEmptyRow(table, unicodeBaseFont, 10, "Nincs megjeleníthető készlettétel a leltáríven.");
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
                    createFont(unicodeBaseFont, 9f, Font.NORMAL, MUTED_TEXT)
            );
            signature.setSpacingBefore(16f);
            document.add(signature);
        }
        return output.toByteArray();
    }

    private void addHeader(Document document, BaseFont unicodeBaseFont, String titleText, String subtitleText) {
        Paragraph title = new Paragraph(titleText, createFont(unicodeBaseFont, 15f, Font.BOLD, HEADER_BG));
        title.setSpacingAfter(4f);
        document.add(title);

        Paragraph subtitle = new Paragraph(subtitleText, createFont(unicodeBaseFont, 9.5f, Font.NORMAL, MUTED_TEXT));
        subtitle.setSpacingAfter(6f);
        document.add(subtitle);
    }

    private void addHeaderCells(PdfPTable table, BaseFont unicodeBaseFont, String... headers) {
        Font headerFont = createFont(unicodeBaseFont, 9f, Font.BOLD, Color.WHITE);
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

    private void addSummaryFooterCell(
            PdfPTable table,
            BaseFont unicodeBaseFont,
            String text,
            int colspan,
            int alignment
    ) {
        PdfPCell cell = new PdfPCell(new Phrase(text, createFont(unicodeBaseFont, 9f, Font.BOLD, Color.BLACK)));
        cell.setColspan(colspan);
        cell.setBackgroundColor(SUBHEADER_BG);
        cell.setBorderColor(BORDER_COLOR);
        cell.setPadding(6f);
        cell.setHorizontalAlignment(alignment);
        table.addCell(cell);
    }

    private void addEmptyRow(PdfPTable table, BaseFont unicodeBaseFont, int colspan, String message) {
        PdfPCell cell = new PdfPCell(new Phrase(message, createFont(unicodeBaseFont, 9.5f, Font.ITALIC, MUTED_TEXT)));
        cell.setColspan(colspan);
        cell.setBorderColor(BORDER_COLOR);
        cell.setPadding(12f);
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        table.addCell(cell);
    }

    private static String findUnicodeFontPath(List<Path> candidates) {
        for (Path candidate : candidates) {
            if (Files.isRegularFile(candidate)) {
                return candidate.toAbsolutePath().toString();
            }
        }
        return null;
    }

    private BaseFont resolveBaseFont() {
        if (unicodeFontPath != null) {
            try {
                return BaseFont.createFont(unicodeFontPath, BaseFont.IDENTITY_H, BaseFont.EMBEDDED, false);
            } catch (IOException | DocumentException ignored) {
                // Fall back to standard CP1250 Helvetica below.
            }
        }
        return null;
    }

    private Font createFont(BaseFont unicodeBaseFont, float size, int style, Color color) {
        if (unicodeBaseFont != null) {
            return new Font(unicodeBaseFont, size, style, color);
        }
        return FontFactory.getFont(FontFactory.HELVETICA, BaseFont.CP1250, BaseFont.NOT_EMBEDDED, size, style, color);
    }
}
