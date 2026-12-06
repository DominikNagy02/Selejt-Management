package hu.unideb.inf.backend.controller.web;

import hu.unideb.inf.backend.service.facade.AdminViewFacade;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/admin/warehouses")
public class AdminWarehouseController {

    private final AdminViewFacade adminViewFacade;

    public AdminWarehouseController(AdminViewFacade adminViewFacade) {
        this.adminViewFacade = adminViewFacade;
    }

    @GetMapping
    public String listWarehouses(Model model) {
        model.addAttribute("activeMenu", "warehouses");
        model.addAttribute("warehouses", adminViewFacade.getWarehouseHierarchy());
        model.addAttribute("currentUsername", adminViewFacade.getCurrentUsername());
        model.addAttribute("currentUserRole", adminViewFacade.getCurrentUserRole());
        return "admin/warehouses/list";
    }
}
