package hu.unideb.inf.backend.controller.web;

import hu.unideb.inf.backend.service.facade.AdminViewFacade;
import hu.unideb.inf.core.dto.UserCreateRequest;
import hu.unideb.inf.core.dto.UserResponse;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.exception.WmsBusinessException;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/admin/users")
public class AdminUserController {

    private final AdminViewFacade adminViewFacade;

    public AdminUserController(AdminViewFacade adminViewFacade) {
        this.adminViewFacade = adminViewFacade;
    }

    @GetMapping
    public String listUsers(Model model) {
        populateUserViewAttributes(model);
        model.addAttribute("userCreateRequest", new UserCreateRequest("", "", "", Role.WORKER, true));
        return "admin/users/list";
    }

    @PostMapping
    public String createUser(
            @Valid @ModelAttribute("userCreateRequest") UserCreateRequest userCreateRequest,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populateUserViewAttributes(model);
            return "admin/users/list";
        }
        try {
            UserResponse created = adminViewFacade.createUser(userCreateRequest);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Felhasználó sikeresen létrehozva: " + created.username() + " (" + created.role() + ")!"
            );
            return "redirect:/admin/users";
        } catch (IllegalArgumentException | WmsBusinessException ex) {
            populateUserViewAttributes(model);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/users/list";
        }
    }

    @PostMapping("/{id}/toggle")
    public String toggleUserActive(@PathVariable("id") Long id, RedirectAttributes redirectAttributes) {
        try {
            UserResponse updated = adminViewFacade.toggleUserActive(id);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    updated.active()
                            ? "Felhasználói fiók sikeresen aktiválva: " + updated.username()
                            : "Felhasználói fiók sikeresen inaktiválva: " + updated.username()
            );
        } catch (IllegalArgumentException | WmsBusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    private void populateUserViewAttributes(Model model) {
        List<UserResponse> users = adminViewFacade.getUsers();
        long activeCount = users.stream().filter(UserResponse::active).count();

        model.addAttribute("activeMenu", "users");
        model.addAttribute("currentUsername", adminViewFacade.getCurrentUsername());
        model.addAttribute("currentUserRole", adminViewFacade.getCurrentUserRole());
        model.addAttribute("users", users);
        model.addAttribute("roles", Role.values());
        model.addAttribute("totalUsers", users.size());
        model.addAttribute("activeUsers", activeCount);
    }
}
