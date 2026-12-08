package hu.unideb.inf.backend.controller.web;

import hu.unideb.inf.backend.service.facade.AdminViewFacade;
import hu.unideb.inf.backend.service.facade.dto.InventoryViewDto;
import hu.unideb.inf.core.dto.InboundRequest;
import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.ShelfSuggestionResponse;
import hu.unideb.inf.core.enums.ZoneType;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import hu.unideb.inf.core.exception.WmsBusinessException;
import hu.unideb.inf.shared.schemas.ValidationConstants;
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
@RequestMapping("/admin/inventory")
public class AdminInventoryController {

    private final AdminViewFacade adminViewFacade;
    private final Clock clock;

    public AdminInventoryController(AdminViewFacade adminViewFacade, Clock clock) {
        this.adminViewFacade = adminViewFacade;
        this.clock = clock;
    }

    @GetMapping
    public String listInventory(
            @RequestParam(name = "query", required = false) String query,
            @RequestParam(name = "shelfId", required = false) Long shelfId,
            @RequestParam(name = "zoneType", required = false) ZoneType zoneType,
            Model model) {
        LocalDate today = LocalDate.now(clock);
        List<InventoryViewDto> items = adminViewFacade.getInventoryItems(query, shelfId, zoneType);

        int totalQuantity = items.stream().mapToInt(InventoryViewDto::quantity).sum();
        int totalReserved = items.stream().mapToInt(InventoryViewDto::reservedQuantity).sum();
        long expiredCount = items.stream().filter(item -> item.isExpired(today)).count();
        long expiringSoonCount = items.stream().filter(item -> item.isExpiringSoon(today)).count();

        populateLayoutAttributes(model);
        model.addAttribute("items", items);
        model.addAttribute("shelves", adminViewFacade.getShelves());
        model.addAttribute("zoneTypes", ZoneType.values());
        model.addAttribute("query", query != null ? query : "");
        model.addAttribute("selectedShelfId", shelfId);
        model.addAttribute("selectedZoneType", zoneType);
        model.addAttribute("today", today);
        model.addAttribute("totalQuantity", totalQuantity);
        model.addAttribute("totalReserved", totalReserved);
        model.addAttribute("expiredCount", expiredCount);
        model.addAttribute("expiringSoonCount", expiringSoonCount);
        return "admin/inventory/list";
    }

    @GetMapping("/new")
    public String showInboundForm(
            @RequestParam(name = "productId", required = false) Long productId,
            @RequestParam(name = "quantity", required = false) Integer quantity,
            @RequestParam(name = "shelfId", required = false) Long shelfId,
            Model model,
            RedirectAttributes redirectAttributes) {
        int effectiveQuantity = (quantity != null && quantity > 0) ? quantity : 1;
        List<ShelfSuggestionResponse> suggestions;
        try {
            suggestions = (productId != null)
                    ? adminViewFacade.suggestShelves(productId, effectiveQuantity)
                    : List.of();
        } catch (ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/admin/inventory";
        }
        Long effectiveShelfId = shelfId;
        if (effectiveShelfId == null && !suggestions.isEmpty()) {
            effectiveShelfId = suggestions.get(0).shelfId();
        }

        populateInboundFormAttributes(model, suggestions, productId != null);
        model.addAttribute("inboundRequest", new InboundRequest(
                productId,
                effectiveShelfId,
                ValidationConstants.DEFAULT_TIER_LEVEL,
                "",
                null,
                effectiveQuantity
        ));
        return "admin/inventory/inbound-form";
    }

    @PostMapping("/new")
    public String registerInbound(
            @Valid @ModelAttribute("inboundRequest") InboundRequest inboundRequest,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            List<ShelfSuggestionResponse> suggestions = resolveSuggestions(inboundRequest);
            populateInboundFormAttributes(model, suggestions, inboundRequest.productId() != null);
            return "admin/inventory/inbound-form";
        }
        try {
            InboundResponse created = adminViewFacade.registerInbound(inboundRequest);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Bevételezés sikeresen rögzítve: " + created.productSku()
                            + " (" + inboundRequest.quantity() + " db, polc: "
                            + created.shelfCode() + ", szint: " + created.tierLevel() + ")!"
            );
            return "redirect:/admin/inventory";
        } catch (IllegalArgumentException | WmsBusinessException ex) {
            List<ShelfSuggestionResponse> suggestions = resolveSuggestions(inboundRequest);
            populateInboundFormAttributes(model, suggestions, inboundRequest.productId() != null);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/inventory/inbound-form";
        }
    }

    private List<ShelfSuggestionResponse> resolveSuggestions(InboundRequest inboundRequest) {
        if (inboundRequest.productId() == null || inboundRequest.quantity() <= 0) {
            return List.of();
        }
        try {
            return adminViewFacade.suggestShelves(inboundRequest.productId(), inboundRequest.quantity());
        } catch (ResourceNotFoundException ex) {
            return List.of();
        }
    }

    private void populateLayoutAttributes(Model model) {
        model.addAttribute("activeMenu", "inventory");
        model.addAttribute("currentUsername", adminViewFacade.getCurrentUsername());
        model.addAttribute("currentUserRole", adminViewFacade.getCurrentUserRole());
    }

    private void populateInboundFormAttributes(
            Model model,
            List<ShelfSuggestionResponse> suggestions,
            boolean suggestionRequested) {
        populateLayoutAttributes(model);
        model.addAttribute("products", adminViewFacade.getProducts(null, null));
        model.addAttribute("shelves", adminViewFacade.getShelves());
        model.addAttribute("shelfSuggestions", suggestions);
        model.addAttribute("suggestionRequested", suggestionRequested);
    }
}
