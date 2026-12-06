package hu.unideb.inf.backend.controller.web;

import hu.unideb.inf.backend.service.facade.AdminViewFacade;
import hu.unideb.inf.backend.service.facade.dto.InventoryViewDto;
import hu.unideb.inf.core.dto.AuditLogResponse;
import hu.unideb.inf.core.dto.ScrapRequest;
import hu.unideb.inf.core.exception.WmsBusinessException;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@Controller
@RequestMapping("/admin/scrap")
public class AdminScrapController {

    private final AdminViewFacade adminViewFacade;
    private final Clock clock;

    public AdminScrapController(AdminViewFacade adminViewFacade, Clock clock) {
        this.adminViewFacade = adminViewFacade;
        this.clock = clock;
    }

    @GetMapping
    public String showScrapView(
            @RequestParam(name = "inventoryId", required = false) Long inventoryId,
            Model model) {
        populateScrapViewAttributes(model);
        model.addAttribute("scrapRequest", new ScrapRequest(inventoryId, 1, ""));
        return "admin/scrap/list";
    }

    @PostMapping
    public String submitScrap(
            @Valid @ModelAttribute("scrapRequest") ScrapRequest scrapRequest,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populateScrapViewAttributes(model);
            return "admin/scrap/list";
        }
        try {
            AuditLogResponse entry = adminViewFacade.scrapInventory(scrapRequest);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Selejtezés sikeresen rögzítve: " + entry.productSku()
                            + " (" + entry.quantity() + " db) – " + entry.reason()
            );
            return "redirect:/admin/scrap";
        } catch (IllegalArgumentException | WmsBusinessException ex) {
            populateScrapViewAttributes(model);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/scrap/list";
        }
    }

    private void populateScrapViewAttributes(Model model) {
        List<InventoryViewDto> availableItems = adminViewFacade.getInventoryItems(null, null, null).stream()
                .filter(item -> item.getAvailableQuantity() > 0)
                .toList();

        model.addAttribute("activeMenu", "scrap");
        model.addAttribute("currentUsername", adminViewFacade.getCurrentUsername());
        model.addAttribute("currentUserRole", adminViewFacade.getCurrentUserRole());
        model.addAttribute("today", LocalDate.now(clock));
        model.addAttribute("expiredItems", adminViewFacade.getExpiredInventoryItems());
        model.addAttribute("inventoryItems", availableItems);
        model.addAttribute("scrapHistory", adminViewFacade.getScrapHistory());
    }
}
