package vn.edu.oosd.beverageshop.web;

import jakarta.servlet.http.HttpServletRequest;
import org.salespointframework.useraccount.Role;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import vn.edu.oosd.beverageshop.account.AccountController;
import vn.edu.oosd.beverageshop.account.CurrentActor;
import vn.edu.oosd.beverageshop.order.OrderHistoryController;
import vn.edu.oosd.beverageshop.statistics.StatisticsController;

/** Controller advice gắn thông tin người dùng hiện tại và mục điều hướng đang chọn vào mọi trang Thymeleaf. */
@ControllerAdvice(assignableTypes = {BusinessPageController.class, AccountController.class,
        OrderHistoryController.class, StatisticsController.class})
public class ShopNavigationAdvice {
    private final CurrentActor actor;
    public ShopNavigationAdvice(CurrentActor actor) { this.actor = actor; }

    @ModelAttribute
    public void navigation(Model model, HttpServletRequest request) {
        String path = request.getServletPath();
        model.addAttribute("shopSection", path.split("/", 3).length > 1 ? path.split("/", 3)[1] : "");
        try {
            var user = actor.seller();
            model.addAttribute("shopUser", new ShopUser(user.getId().toString(), user.getUsername(),
                    user.hasRole(Role.of("MANAGER"))));
        } catch (AccessDeniedException anonymousOrLocked) {
            // Login and access-denied views also use the shared layout. Controllers/APIs enforce access.
            model.addAttribute("shopUser", null);
        }
    }

    public record ShopUser(String id, String username, boolean manager) {}
}
