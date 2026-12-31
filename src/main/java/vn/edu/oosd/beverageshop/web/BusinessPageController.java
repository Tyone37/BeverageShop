package vn.edu.oosd.beverageshop.web;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import vn.edu.oosd.beverageshop.account.CurrentActor;

/** Only serves views. Business reads and writes continue through the existing JSON APIs. */
@Controller
public class BusinessPageController {
    private final CurrentActor actor;

    public BusinessPageController(CurrentActor actor) { this.actor = actor; }

    @GetMapping("/beverages")
    public String beverages() { actor.seller(); return "business/beverages"; }

    @GetMapping("/beverages/new")
    public String newBeverage(Model model) { return form(model, false, null, "business/beverage-form"); }

    @GetMapping("/beverages/{id}/edit")
    public String editBeverage(@PathVariable String id, Model model) {
        return form(model, true, id, "business/beverage-form");
    }

    @GetMapping("/combos")
    public String combos() { actor.seller(); return "business/combos"; }

    @GetMapping("/combos/new")
    public String newCombo(Model model) { return form(model, false, null, "business/combo-form"); }

    @GetMapping("/combos/{id}/edit")
    public String editCombo(@PathVariable String id, Model model) {
        return form(model, true, id, "business/combo-form");
    }

    @GetMapping("/inventory")
    public String inventory() { actor.seller(); return "business/inventory"; }

    @GetMapping("/sales")
    public String sales() { actor.seller(); return "business/sales"; }

    @GetMapping("/cart")
    public String cart() { actor.seller(); return "redirect:/sales#cart"; }

    private String form(Model model, boolean editing, String id, String view) {
        actor.manager();
        model.addAttribute("editing", editing);
        model.addAttribute("pageItemId", id);
        return view;
    }

    @ExceptionHandler(AccessDeniedException.class)
    public String denied(HttpServletResponse response, Model model) {
        response.setStatus(403);
        model.addAttribute("message", "Bạn không có quyền thực hiện chức năng này hoặc tài khoản đã bị khóa.");
        return "account/error";
    }
}
