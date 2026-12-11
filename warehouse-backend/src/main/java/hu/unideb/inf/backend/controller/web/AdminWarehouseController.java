package hu.unideb.inf.backend.controller.web;

import hu.unideb.inf.backend.service.facade.AdminViewFacade;
import hu.unideb.inf.core.dto.ShelfRequest;
import hu.unideb.inf.core.dto.ShelfResponse;
import hu.unideb.inf.core.dto.WarehouseRequest;
import hu.unideb.inf.core.dto.WarehouseResponse;
import hu.unideb.inf.core.dto.ZoneRequest;
import hu.unideb.inf.core.dto.ZoneResponse;
import hu.unideb.inf.core.enums.StorageType;
import hu.unideb.inf.core.enums.ZoneType;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import hu.unideb.inf.core.exception.WmsBusinessException;
import hu.unideb.inf.shared.schemas.ValidationConstants;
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
@RequestMapping("/admin/warehouses")
public class AdminWarehouseController {

    private final AdminViewFacade adminViewFacade;

    public AdminWarehouseController(AdminViewFacade adminViewFacade) {
        this.adminViewFacade = adminViewFacade;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public String listWarehouses(Model model) {
        populateLayoutAttributes(model);
        model.addAttribute("canManageMasterData", canManageMasterData());
        model.addAttribute("warehouses", adminViewFacade.getWarehouseHierarchy());
        return "admin/warehouses/list";
    }

    @GetMapping("/new")
    @PreAuthorize("hasRole('ADMIN')")
    public String showCreateWarehouseForm(Model model) {
        populateLayoutAttributes(model);
        model.addAttribute("warehouseRequest", new WarehouseRequest("", "", "", true));
        model.addAttribute("isEdit", false);
        model.addAttribute("warehouseId", null);
        return "admin/warehouses/warehouse-form";
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public String createWarehouse(
            @Valid @ModelAttribute("warehouseRequest") WarehouseRequest warehouseRequest,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populateLayoutAttributes(model);
            model.addAttribute("isEdit", false);
            model.addAttribute("warehouseId", null);
            return "admin/warehouses/warehouse-form";
        }
        try {
            adminViewFacade.createWarehouse(warehouseRequest);
            redirectAttributes.addFlashAttribute("successMessage", "Raktár sikeresen rögzítve!");
            return "redirect:/admin/warehouses";
        } catch (IllegalArgumentException | WmsBusinessException ex) {
            populateLayoutAttributes(model);
            model.addAttribute("isEdit", false);
            model.addAttribute("warehouseId", null);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/warehouses/warehouse-form";
        }
    }

    @GetMapping("/{id}/edit")
    @PreAuthorize("hasRole('ADMIN')")
    public String showEditWarehouseForm(
            @PathVariable("id") Long id,
            Model model,
            RedirectAttributes redirectAttributes) {
        WarehouseResponse warehouse;
        try {
            warehouse = adminViewFacade.getWarehouseById(id);
        } catch (ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/admin/warehouses";
        }
        populateLayoutAttributes(model);
        model.addAttribute("warehouseRequest", new WarehouseRequest(
                warehouse.code(),
                warehouse.name(),
                warehouse.address(),
                warehouse.active()
        ));
        model.addAttribute("isEdit", true);
        model.addAttribute("warehouseId", id);
        return "admin/warehouses/warehouse-form";
    }

    @PostMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public String updateWarehouse(
            @PathVariable("id") Long id,
            @Valid @ModelAttribute("warehouseRequest") WarehouseRequest warehouseRequest,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populateLayoutAttributes(model);
            model.addAttribute("isEdit", true);
            model.addAttribute("warehouseId", id);
            return "admin/warehouses/warehouse-form";
        }
        try {
            adminViewFacade.updateWarehouse(id, warehouseRequest);
            redirectAttributes.addFlashAttribute("successMessage", "Raktár sikeresen módosítva!");
            return "redirect:/admin/warehouses";
        } catch (IllegalArgumentException | WmsBusinessException ex) {
            populateLayoutAttributes(model);
            model.addAttribute("isEdit", true);
            model.addAttribute("warehouseId", id);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/warehouses/warehouse-form";
        }
    }

    @PostMapping("/{id}/toggle")
    @PreAuthorize("hasRole('ADMIN')")
    public String toggleWarehouseActive(@PathVariable("id") Long id, RedirectAttributes redirectAttributes) {
        try {
            WarehouseResponse updated = adminViewFacade.toggleWarehouseActive(id);
            redirectAttributes.addFlashAttribute("successMessage",
                    updated.active() ? "Raktár sikeresen aktiválva!" : "Raktár sikeresen inaktiválva!");
        } catch (IllegalArgumentException | WmsBusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/warehouses";
    }

    @GetMapping("/zones/new")
    @PreAuthorize("hasRole('ADMIN')")
    public String showCreateZoneForm(
            @RequestParam(name = "warehouseId", required = false) Long warehouseId,
            Model model) {
        populateZoneFormAttributes(model, false, null);
        model.addAttribute("zoneRequest", new ZoneRequest(warehouseId, "", "", ZoneType.NORMAL, true));
        return "admin/warehouses/zone-form";
    }

    @PostMapping("/zones")
    @PreAuthorize("hasRole('ADMIN')")
    public String createZone(
            @Valid @ModelAttribute("zoneRequest") ZoneRequest zoneRequest,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populateZoneFormAttributes(model, false, null);
            return "admin/warehouses/zone-form";
        }
        try {
            adminViewFacade.createZone(zoneRequest);
            redirectAttributes.addFlashAttribute("successMessage", "Tárolózóna sikeresen rögzítve!");
            return "redirect:/admin/warehouses";
        } catch (IllegalArgumentException | WmsBusinessException ex) {
            populateZoneFormAttributes(model, false, null);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/warehouses/zone-form";
        }
    }

    @GetMapping("/zones/{id}/edit")
    @PreAuthorize("hasRole('ADMIN')")
    public String showEditZoneForm(
            @PathVariable("id") Long id,
            Model model,
            RedirectAttributes redirectAttributes) {
        ZoneResponse zone;
        try {
            zone = adminViewFacade.getZoneById(id);
        } catch (ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/admin/warehouses";
        }
        populateZoneFormAttributes(model, true, id);
        model.addAttribute("zoneRequest", new ZoneRequest(
                zone.warehouseId(),
                zone.code(),
                zone.name(),
                zone.zoneType(),
                zone.active()
        ));
        return "admin/warehouses/zone-form";
    }

    @PostMapping("/zones/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public String updateZone(
            @PathVariable("id") Long id,
            @Valid @ModelAttribute("zoneRequest") ZoneRequest zoneRequest,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populateZoneFormAttributes(model, true, id);
            return "admin/warehouses/zone-form";
        }
        try {
            adminViewFacade.updateZone(id, zoneRequest);
            redirectAttributes.addFlashAttribute("successMessage", "Tárolózóna sikeresen módosítva!");
            return "redirect:/admin/warehouses";
        } catch (IllegalArgumentException | WmsBusinessException ex) {
            populateZoneFormAttributes(model, true, id);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/warehouses/zone-form";
        }
    }

    @PostMapping("/zones/{id}/toggle")
    @PreAuthorize("hasRole('ADMIN')")
    public String toggleZoneActive(@PathVariable("id") Long id, RedirectAttributes redirectAttributes) {
        try {
            ZoneResponse updated = adminViewFacade.toggleZoneActive(id);
            redirectAttributes.addFlashAttribute("successMessage",
                    updated.active() ? "Tárolózóna sikeresen aktiválva!" : "Tárolózóna sikeresen inaktiválva!");
        } catch (IllegalArgumentException | WmsBusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/warehouses";
    }

    @GetMapping("/shelves/new")
    @PreAuthorize("hasRole('ADMIN')")
    public String showCreateShelfForm(
            @RequestParam(name = "zoneId", required = false) Long zoneId,
            Model model) {
        populateShelfFormAttributes(model, false, null);
        model.addAttribute("shelfRequest", new ShelfRequest(
                zoneId,
                "",
                StorageType.RACK,
                ValidationConstants.MIN_TIERS,
                null,
                null,
                true
        ));
        return "admin/warehouses/shelf-form";
    }

    @PostMapping("/shelves")
    @PreAuthorize("hasRole('ADMIN')")
    public String createShelf(
            @Valid @ModelAttribute("shelfRequest") ShelfRequest shelfRequest,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populateShelfFormAttributes(model, false, null);
            return "admin/warehouses/shelf-form";
        }
        try {
            adminViewFacade.createShelf(shelfRequest);
            redirectAttributes.addFlashAttribute("successMessage", "Polc sikeresen rögzítve!");
            return "redirect:/admin/warehouses";
        } catch (IllegalArgumentException | WmsBusinessException ex) {
            populateShelfFormAttributes(model, false, null);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/warehouses/shelf-form";
        }
    }

    @GetMapping("/shelves/{id}/edit")
    @PreAuthorize("hasRole('ADMIN')")
    public String showEditShelfForm(
            @PathVariable("id") Long id,
            Model model,
            RedirectAttributes redirectAttributes) {
        ShelfResponse shelf;
        try {
            shelf = adminViewFacade.getShelfById(id);
        } catch (ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/admin/warehouses";
        }
        populateShelfFormAttributes(model, true, id);
        model.addAttribute("shelfRequest", new ShelfRequest(
                shelf.zoneId(),
                shelf.code(),
                shelf.storageType(),
                shelf.maxTiers(),
                shelf.maxWeightKg(),
                shelf.maxVolumeM3(),
                shelf.active()
        ));
        return "admin/warehouses/shelf-form";
    }

    @PostMapping("/shelves/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public String updateShelf(
            @PathVariable("id") Long id,
            @Valid @ModelAttribute("shelfRequest") ShelfRequest shelfRequest,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {
        ShelfResponse existing;
        try {
            existing = adminViewFacade.getShelfById(id);
        } catch (ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/admin/warehouses";
        }
        if (!bindingResult.hasFieldErrors("maxWeightKg")
                && shelfRequest.maxWeightKg() != null
                && shelfRequest.maxWeightKg().compareTo(existing.currentWeightKg()) < 0) {
            bindingResult.rejectValue(
                    "maxWeightKg",
                    "capacity.belowCurrentWeight",
                    "A maximális súly nem csökkenthető a jelenlegi terhelés (" + existing.currentWeightKg() + " kg) alá."
            );
        }
        if (!bindingResult.hasFieldErrors("maxVolumeM3")
                && shelfRequest.maxVolumeM3() != null
                && shelfRequest.maxVolumeM3().compareTo(existing.currentVolumeM3()) < 0) {
            bindingResult.rejectValue(
                    "maxVolumeM3",
                    "capacity.belowCurrentVolume",
                    "A maximális térfogat nem csökkenthető a jelenlegi terhelés (" + existing.currentVolumeM3() + " m³) alá."
            );
        }
        if (bindingResult.hasErrors()) {
            populateShelfFormAttributes(model, true, id);
            return "admin/warehouses/shelf-form";
        }
        try {
            adminViewFacade.updateShelf(id, shelfRequest);
            redirectAttributes.addFlashAttribute("successMessage", "Polc sikeresen módosítva!");
            return "redirect:/admin/warehouses";
        } catch (IllegalArgumentException | WmsBusinessException ex) {
            populateShelfFormAttributes(model, true, id);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/warehouses/shelf-form";
        }
    }

    @PostMapping("/shelves/{id}/toggle")
    @PreAuthorize("hasRole('ADMIN')")
    public String toggleShelfActive(@PathVariable("id") Long id, RedirectAttributes redirectAttributes) {
        try {
            ShelfResponse updated = adminViewFacade.toggleShelfActive(id);
            redirectAttributes.addFlashAttribute("successMessage",
                    updated.active() ? "Polc sikeresen aktiválva!" : "Polc sikeresen inaktiválva!");
        } catch (IllegalArgumentException | WmsBusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/warehouses";
    }

    private void populateLayoutAttributes(Model model) {
        model.addAttribute("activeMenu", "warehouses");
        model.addAttribute("currentUsername", adminViewFacade.getCurrentUsername());
        model.addAttribute("currentUserRole", adminViewFacade.getCurrentUserRole());
    }

    private void populateZoneFormAttributes(Model model, boolean isEdit, Long zoneId) {
        populateLayoutAttributes(model);
        model.addAttribute("warehouses", adminViewFacade.getWarehouses());
        model.addAttribute("zoneTypes", ZoneType.values());
        model.addAttribute("isEdit", isEdit);
        model.addAttribute("zoneId", zoneId);
    }

    private void populateShelfFormAttributes(Model model, boolean isEdit, Long shelfId) {
        populateLayoutAttributes(model);
        model.addAttribute("zones", adminViewFacade.getZones());
        model.addAttribute("storageTypes", StorageType.values());
        model.addAttribute("isEdit", isEdit);
        model.addAttribute("shelfId", shelfId);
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
