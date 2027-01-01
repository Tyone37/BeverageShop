package vn.edu.oosd.beverageshop.account;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.oosd.beverageshop.shared.BusinessException;

/** Controller MVC xử lý đăng nhập, trang chủ và quản lý tài khoản nhân viên cho vai trò quản lý. */
@Controller
public class AccountController {
    private final AccountService accounts;
    private final CurrentActor actor;

    public AccountController(AccountService accounts, CurrentActor actor) { this.accounts = accounts; this.actor = actor; }

    @GetMapping("/login")
    public String login() { return "account/login"; }

    @GetMapping("/")
    public String home(Model model) {
        var user = actor.seller();
        model.addAttribute("username", user.getUsername());
        model.addAttribute("manager", user.hasRole(org.salespointframework.useraccount.Role.of("MANAGER")));
        return "account/home";
    }

    @GetMapping("/accounts")
    public String list(Model model) { model.addAttribute("accounts", accounts.staffAccounts()); return "account/list"; }

    @GetMapping("/accounts/new")
    public String createForm(Model model) {
        actor.manager();
        model.addAttribute("form", new StaffForm.Create("", "", "", "", ""));
        return "account/create";
    }

    @PostMapping("/accounts")
    public String create(@Valid @ModelAttribute("form") StaffForm.Create form, BindingResult errors,
                         RedirectAttributes redirect) {
        actor.manager();
        if (errors.hasErrors()) return "account/create";
        try {
            accounts.createStaff(form);
        } catch (BusinessException failure) {
            if (!"USERNAME_EXISTS".equals(failure.getCode()) && !"EMAIL_EXISTS".equals(failure.getCode())) throw failure;
            errors.rejectValue("EMAIL_EXISTS".equals(failure.getCode()) ? "email" : "username", "duplicate", failure.getMessage());
            return "account/create";
        } catch (DataIntegrityViolationException failure) {
            // Bao gồm hai quản lý cùng tạo một username; giao dịch service đã rollback.
            errors.reject("saveFailed", "Không thể lưu tài khoản; tên đăng nhập có thể vừa được sử dụng. Vui lòng kiểm tra lại.");
            return "account/create";
        }
        redirect.addFlashAttribute("success", "Đã tạo tài khoản nhân viên");
        return "redirect:/accounts";
    }

    @GetMapping("/accounts/{id}/edit")
    public String editForm(@PathVariable String id, Model model) {
        var staff = accounts.staff(id);
        model.addAttribute("staff", staff);
        model.addAttribute("form", new StaffForm.Profile(staff.firstName(), staff.lastName(), staff.email()));
        return "account/edit";
    }

    @PostMapping("/accounts/{id}/edit")
    public String edit(@PathVariable String id, @Valid @ModelAttribute("form") StaffForm.Profile form,
                       BindingResult errors, Model model, RedirectAttributes redirect) {
        model.addAttribute("staff", accounts.staff(id));
        if (errors.hasErrors()) return "account/edit";
        try {
            accounts.updateStaff(id, form);
        } catch (BusinessException failure) {
            if (!"EMAIL_EXISTS".equals(failure.getCode())) throw failure;
            errors.rejectValue("email", "duplicate", failure.getMessage());
            return "account/edit";
        } catch (DataIntegrityViolationException failure) {
            errors.reject("saveFailed", "Không thể lưu hồ sơ; vui lòng kiểm tra lại email và thử lại.");
            return "account/edit";
        }
        redirect.addFlashAttribute("success", "Đã cập nhật hồ sơ nhân viên");
        return "redirect:/accounts";
    }

    @PostMapping("/accounts/{id}/status")
    public String status(@PathVariable String id, @RequestParam boolean enabled, RedirectAttributes redirect) {
        accounts.setEnabled(id, enabled);
        redirect.addFlashAttribute("success", enabled ? "Đã mở khóa tài khoản" : "Đã khóa tài khoản");
        return "redirect:/accounts";
    }

    @ExceptionHandler(AccessDeniedException.class)
    public String denied(HttpServletResponse response, Model model) {
        response.setStatus(403);
        model.addAttribute("message", "Bạn không có quyền truy cập hoặc tài khoản đã bị khóa.");
        return "account/error";
    }

    @ExceptionHandler(BusinessException.class)
    public String missing(BusinessException failure, HttpServletResponse response, Model model) {
        response.setStatus("ACCOUNT_NOT_FOUND".equals(failure.getCode()) ? 404 : 409);
        model.addAttribute("message", failure.getMessage());
        return "account/error";
    }
}
