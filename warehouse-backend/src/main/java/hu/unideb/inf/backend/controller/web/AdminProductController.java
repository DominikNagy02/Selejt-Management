package hu.unideb.inf.backend.controller.web;

import hu.unideb.inf.backend.service.facade.AdminViewFacade;
import hu.unideb.inf.core.dto.ProductRequest;
import hu.unideb.inf.core.dto.ProductResponse;
import hu.unideb.inf.core.enums.ZoneType;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import hu.unideb.inf.core.exception.WmsBusinessException;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/products")
public class AdminProductController {

    private final AdminViewFacade adminViewFacade;

    public AdminProductController(AdminViewFacade adminViewFacade) {
        this.adminViewFacade = adminViewFacade;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public String listProducts(
            @RequestParam(name = "query", required = false) String query,
            @RequestParam(name = "zoneType", required = false) ZoneType zoneType,
            Model model) {
        model.addAttribute("activeMenu", "products");
        model.addAttribute("products", adminViewFacade.getProducts(query, zoneType));
        model.addAttribute("zoneTypes", ZoneType.values());
        model.addAttribute("query", query != null ? query : "");
        model.addAttribute("selectedZoneType", zoneType);
        model.addAttribute("canManageMasterData", canManageMasterData());
        model.addAttribute("currentUsername", adminViewFacade.getCurrentUsername());
        model.addAttribute("currentUserRole", adminViewFacade.getCurrentUserRole());
        return "admin/products/list";
    }

    @GetMapping("/new")
    @PreAuthorize("hasRole('ADMIN')")
    public String showCreateForm(Model model) {
        model.addAttribute("activeMenu", "products");
        model.addAttribute("productRequest", new ProductRequest(
                "",
                "",
                "",
                "",
                null,
                null,
                false,
                ZoneType.NORMAL,
                0,
                true
        ));
        model.addAttribute("zoneTypes", ZoneType.values());
        model.addAttribute("isEdit", false);
        model.addAttribute("productId", null);
        model.addAttribute("currentUsername", adminViewFacade.getCurrentUsername());
        model.addAttribute("currentUserRole", adminViewFacade.getCurrentUserRole());
        return "admin/products/form";
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public String createProduct(
            @Valid @ModelAttribute("productRequest") ProductRequest productRequest,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populateFormAttributes(model, false, null);
            return "admin/products/form";
        }
        try {
            adminViewFacade.createProduct(productRequest);
            redirectAttributes.addFlashAttribute("successMessage", "Termék sikeresen rögzítve!");
            return "redirect:/admin/products";
        } catch (IllegalArgumentException | WmsBusinessException ex) {
            populateFormAttributes(model, false, null);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/products/form";
        }
    }

    @GetMapping("/{id}/edit")
    @PreAuthorize("hasRole('ADMIN')")
    public String showEditForm(
            @PathVariable("id") Long id,
            Model model,
            RedirectAttributes redirectAttributes) {
        ProductResponse product;
        try {
            product = adminViewFacade.getProductById(id);
        } catch (ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/admin/products";
        }
        ProductRequest productRequest = new ProductRequest(
                product.sku(),
                product.barcode(),
                product.name(),
                product.description(),
                product.unitWeightKg(),
                product.unitVolumeM3(),
                product.requiresExpiry(),
                product.requiredZoneType(),
                product.minStockLevel(),
                product.active()
        );
        model.addAttribute("activeMenu", "products");
        model.addAttribute("productRequest", productRequest);
        model.addAttribute("zoneTypes", ZoneType.values());
        model.addAttribute("isEdit", true);
        model.addAttribute("productId", id);
        model.addAttribute("currentUsername", adminViewFacade.getCurrentUsername());
        model.addAttribute("currentUserRole", adminViewFacade.getCurrentUserRole());
        return "admin/products/form";
    }

    @PostMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public String updateProduct(
            @PathVariable("id") Long id,
            @Valid @ModelAttribute("productRequest") ProductRequest productRequest,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populateFormAttributes(model, true, id);
            return "admin/products/form";
        }
        try {
            adminViewFacade.updateProduct(id, productRequest);
            redirectAttributes.addFlashAttribute("successMessage", "Termék sikeresen módosítva!");
            return "redirect:/admin/products";
        } catch (IllegalArgumentException | WmsBusinessException ex) {
            populateFormAttributes(model, true, id);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/products/form";
        }
    }

    private void populateFormAttributes(Model model, boolean isEdit, Long productId) {
        model.addAttribute("activeMenu", "products");
        model.addAttribute("zoneTypes", ZoneType.values());
        model.addAttribute("isEdit", isEdit);
        model.addAttribute("productId", productId);
        model.addAttribute("currentUsername", adminViewFacade.getCurrentUsername());
        model.addAttribute("currentUserRole", adminViewFacade.getCurrentUserRole());
    }

    private boolean canManageMasterData() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
