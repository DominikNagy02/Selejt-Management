package hu.unideb.inf.backend.controller.web;

import hu.unideb.inf.backend.service.facade.AdminViewFacade;
import hu.unideb.inf.core.dto.AuditLogResponse;
import hu.unideb.inf.core.enums.MovementType;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.List;

@Controller
@RequestMapping("/admin/audit")
public class AdminAuditController {

    private final AdminViewFacade adminViewFacade;

    public AdminAuditController(AdminViewFacade adminViewFacade) {
        this.adminViewFacade = adminViewFacade;
    }

    @GetMapping
    public String listAuditLogs(
            @RequestParam(name = "movementType", required = false) MovementType movementType,
            @RequestParam(name = "sku", required = false) String sku,
            @RequestParam(name = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(name = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            Model model) {
        List<AuditLogResponse> auditLogs;
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            auditLogs = List.of();
            model.addAttribute("errorMessage", "A kezdő dátum nem lehet későbbi a záró dátumnál.");
        } else {
            auditLogs = adminViewFacade.getAuditLogs(movementType, sku, fromDate, toDate);
        }

        int totalMovedQuantity = auditLogs.stream().mapToInt(AuditLogResponse::quantity).sum();
        long scrapCount = auditLogs.stream()
                .filter(entry -> entry.movementType() == MovementType.SCRAP)
                .count();

        model.addAttribute("activeMenu", "audit");
        model.addAttribute("currentUsername", adminViewFacade.getCurrentUsername());
        model.addAttribute("currentUserRole", adminViewFacade.getCurrentUserRole());
        model.addAttribute("auditLogs", auditLogs);
        model.addAttribute("movementTypes", MovementType.values());
        model.addAttribute("selectedMovementType", movementType);
        model.addAttribute("sku", sku != null ? sku : "");
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        model.addAttribute("totalMovedQuantity", totalMovedQuantity);
        model.addAttribute("scrapCount", scrapCount);
        return "admin/audit/list";
    }
}
