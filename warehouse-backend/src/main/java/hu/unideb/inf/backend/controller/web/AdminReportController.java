package hu.unideb.inf.backend.controller.web;

import hu.unideb.inf.backend.service.facade.AdminViewFacade;
import hu.unideb.inf.backend.service.facade.dto.InventoryViewDto;
import hu.unideb.inf.backend.service.report.InventoryPdfExportService;
import hu.unideb.inf.core.enums.ZoneType;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Controller
@RequestMapping("/admin/reports")
public class AdminReportController {

    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final AdminViewFacade adminViewFacade;
    private final InventoryPdfExportService inventoryPdfExportService;
    private final Clock clock;

    public AdminReportController(
            AdminViewFacade adminViewFacade,
            InventoryPdfExportService inventoryPdfExportService,
            Clock clock
    ) {
        this.adminViewFacade = adminViewFacade;
        this.inventoryPdfExportService = inventoryPdfExportService;
        this.clock = clock;
    }

    @GetMapping(value = "/inventory-pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> exportInventoryPdf(
            @RequestParam(name = "query", required = false) String query,
            @RequestParam(name = "shelfId", required = false) Long shelfId,
            @RequestParam(name = "zoneType", required = false) ZoneType zoneType) {
        List<InventoryViewDto> items = adminViewFacade.getInventoryItems(query, shelfId, zoneType);
        byte[] pdfBytes = inventoryPdfExportService.exportInventoryItems(items);
        String filename = inventoryPdfExportService.buildFilename("inventory-sheet");
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename).build().toString()
                )
                .body(pdfBytes);
    }

    @GetMapping("/print-sheet")
    public String printSheet(
            @RequestParam(name = "query", required = false) String query,
            @RequestParam(name = "shelfId", required = false) Long shelfId,
            @RequestParam(name = "zoneType", required = false) ZoneType zoneType,
            Model model) {
        LocalDate today = LocalDate.now(clock);
        String generatedAt = ZonedDateTime.now(clock).format(TIMESTAMP_FORMAT);
        List<InventoryViewDto> items = adminViewFacade.getInventoryItems(query, shelfId, zoneType);

        int totalQuantity = items.stream().mapToInt(InventoryViewDto::quantity).sum();
        int totalReserved = items.stream().mapToInt(InventoryViewDto::reservedQuantity).sum();
        int totalAvailable = items.stream().mapToInt(InventoryViewDto::getAvailableQuantity).sum();

        model.addAttribute("activeMenu", "reports");
        model.addAttribute("currentUsername", adminViewFacade.getCurrentUsername());
        model.addAttribute("currentUserRole", adminViewFacade.getCurrentUserRole());
        model.addAttribute("items", items);
        model.addAttribute("shelves", adminViewFacade.getShelves());
        model.addAttribute("zoneTypes", ZoneType.values());
        model.addAttribute("query", query != null ? query : "");
        model.addAttribute("selectedShelfId", shelfId);
        model.addAttribute("selectedZoneType", zoneType);
        model.addAttribute("today", today);
        model.addAttribute("generatedAt", generatedAt);
        model.addAttribute("totalQuantity", totalQuantity);
        model.addAttribute("totalReserved", totalReserved);
        model.addAttribute("totalAvailable", totalAvailable);
        return "admin/reports/print-sheet";
    }
}
