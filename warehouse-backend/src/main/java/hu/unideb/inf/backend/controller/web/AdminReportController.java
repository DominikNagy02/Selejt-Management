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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@Controller
@RequestMapping("/admin/reports")
public class AdminReportController {

    private final AdminViewFacade adminViewFacade;
    private final InventoryPdfExportService inventoryPdfExportService;

    public AdminReportController(
            AdminViewFacade adminViewFacade,
            InventoryPdfExportService inventoryPdfExportService
    ) {
        this.adminViewFacade = adminViewFacade;
        this.inventoryPdfExportService = inventoryPdfExportService;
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
}
