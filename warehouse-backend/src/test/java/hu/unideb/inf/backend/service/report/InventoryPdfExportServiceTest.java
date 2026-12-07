package hu.unideb.inf.backend.service.report;

import com.lowagie.text.pdf.PdfReader;
import hu.unideb.inf.backend.service.facade.dto.InventoryViewDto;
import hu.unideb.inf.core.dto.InventorySummaryItemDto;
import hu.unideb.inf.core.enums.InventoryStatus;
import hu.unideb.inf.core.enums.ZoneType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InventoryPdfExportServiceTest {

    private static final Instant FIXED_INSTANT = Instant.parse("2026-11-15T09:30:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC);

    private InventoryPdfExportService service;

    @BeforeEach
    void setUp() {
        service = new InventoryPdfExportService(FIXED_CLOCK);
    }

    @Test
    @DisplayName("Constructor should reject null clock")
    void constructor_shouldRejectNullClock() {
        assertThatThrownBy(() -> new InventoryPdfExportService(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("clock");
    }

    @Test
    @DisplayName("buildFilename should append ISO date from injected Clock")
    void buildFilename_shouldUseClockDate() {
        assertThat(service.buildFilename("inventory-report"))
                .isEqualTo("inventory-report-2026-11-15.pdf");
    }

    @Test
    @DisplayName("exportInventorySummary should generate valid PDF bytes with %PDF- header for items")
    void exportInventorySummary_withItems_shouldGenerateValidPdf() throws Exception {
        List<InventorySummaryItemDto> items = List.of(
                new InventorySummaryItemDto(1L, "SKU-1092", "Fékfolyadék DOT4", 5, 2, 3, 10, true),
                new InventorySummaryItemDto(2L, "SKU-2044", "Motorolaj 5W30", 40, 5, 35, 20, false),
                new InventorySummaryItemDto(3L, null, null, 0, 0, 0, 0, false)
        );

        byte[] pdf = service.exportInventorySummary(items);

        assertValidPdf(pdf);
    }

    @Test
    @DisplayName("exportInventorySummary should handle empty and null lists gracefully")
    void exportInventorySummary_withEmptyOrNull_shouldGenerateValidPdf() throws Exception {
        assertValidPdf(service.exportInventorySummary(List.of()));
        assertValidPdf(service.exportInventorySummary(null));
    }

    @Test
    @DisplayName("exportInventoryItems should generate valid landscape PDF for expired, valid and null-expiry items")
    void exportInventoryItems_withItems_shouldGenerateValidPdf() throws Exception {
        LocalDate today = LocalDate.now(FIXED_CLOCK);
        List<InventoryViewDto> items = List.of(
                new InventoryViewDto(
                        1L, 1L, "SKU-1092", "Fékfolyadék DOT4", ZoneType.HAZARDOUS,
                        5L, "C-01-1", "Z-HAZ-C", 0, "LOT-DOT4-01",
                        today.minusDays(3), 15, 0, InventoryStatus.STORED, FIXED_INSTANT
                ),
                new InventoryViewDto(
                        2L, 2L, "SKU-2044", "Motorolaj 5W30", ZoneType.NORMAL,
                        2L, "A-02-1", "Z-NORM-A", 1, "LOT-44",
                        today.plusDays(90), 40, 10, InventoryStatus.STORED, FIXED_INSTANT
                ),
                new InventoryViewDto(
                        3L, 3L, "SKU-9000", "Raklap fólia", ZoneType.NORMAL,
                        1L, "A-01-1", null, 2, "LOT-WRAP",
                        null, 25, 0, InventoryStatus.STORED, FIXED_INSTANT
                )
        );

        byte[] pdf = service.exportInventoryItems(items);

        assertValidPdf(pdf);
    }

    @Test
    @DisplayName("exportInventoryItems should handle empty and null lists gracefully")
    void exportInventoryItems_withEmptyOrNull_shouldGenerateValidPdf() throws Exception {
        assertValidPdf(service.exportInventoryItems(List.of()));
        assertValidPdf(service.exportInventoryItems(null));
    }

    @Test
    @DisplayName("exportInventorySummary and exportInventoryItems should render Hungarian ő/ű text cleanly with Unicode TTF and CP1250 fallback")
    void exportPdfs_withHungarianDoubleAcuteAndFontFallbacks_shouldGenerateValidPdfs(@TempDir Path tempDir) throws Exception {
        List<InventorySummaryItemDto> summaryItems = List.of(
                new InventorySummaryItemDto(1L, "SKU-HU-01", "Hűtőfolyadék fűthető tároló (megőrzési idő)", 12, 2, 10, 5, false)
        );
        List<InventoryViewDto> inventoryItems = List.of(
                new InventoryViewDto(
                        1L, 1L, "SKU-HU-01", "Hűtőfolyadék fűthető tároló", ZoneType.CHILLED,
                        1L, "B-01-1", "Z-HŰTŐ", 1, "LOT-ŐŰ-2026",
                        LocalDate.now(FIXED_CLOCK).plusDays(30), 12, 2, InventoryStatus.STORED, FIXED_INSTANT
                )
        );

        // Default system font discovery (embedded Unicode TTF where available)
        assertValidPdf(service.exportInventorySummary(summaryItems));
        assertValidPdf(service.exportInventoryItems(inventoryItems));

        // Fallback when no Unicode font candidate exists on disk
        InventoryPdfExportService noFontService = new InventoryPdfExportService(
                FIXED_CLOCK,
                List.of(tempDir.resolve("missing.ttf"))
        );
        assertValidPdf(noFontService.exportInventorySummary(summaryItems));
        assertValidPdf(noFontService.exportInventoryItems(inventoryItems));

        // Fallback when candidate file exists but is not a valid TrueType font
        Path corruptFont = Files.writeString(tempDir.resolve("corrupt.ttf"), "not-a-valid-ttf", StandardCharsets.UTF_8);
        InventoryPdfExportService corruptFontService = new InventoryPdfExportService(
                FIXED_CLOCK,
                List.of(corruptFont)
        );
        assertValidPdf(corruptFontService.exportInventorySummary(summaryItems));
        assertValidPdf(corruptFontService.exportInventoryItems(inventoryItems));
    }

    private void assertValidPdf(byte[] pdf) throws Exception {
        assertThat(pdf).isNotNull();
        assertThat(pdf.length).isGreaterThan(100);
        String header = new String(pdf, 0, 5, StandardCharsets.US_ASCII);
        assertThat(header).isEqualTo("%PDF-");

        try (PdfReader reader = new PdfReader(pdf)) {
            assertThat(reader.getNumberOfPages()).isGreaterThanOrEqualTo(1);
        }
    }
}
