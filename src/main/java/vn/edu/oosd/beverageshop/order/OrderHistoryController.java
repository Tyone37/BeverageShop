package vn.edu.oosd.beverageshop.order;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import vn.edu.oosd.beverageshop.shared.BusinessException;

/** Controller MVC phục vụ giao diện tra cứu danh sách và chi tiết lịch sử đơn hàng theo phân quyền. */
@Controller
@RequestMapping("/orders")
public class OrderHistoryController {
    private final OrderQueryService queries;
    public OrderHistoryController(OrderQueryService queries) { this.queries = queries; }

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, Model model) {
        model.addAttribute("orders", queries.visibleOrders(q));
        model.addAttribute("q", q);
        return "order/list";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable String id, Model model) {
        model.addAttribute("detail", queries.detail(id));
        return "order/detail";
    }

    @ExceptionHandler(BusinessException.class)
    public String business(BusinessException failure, HttpServletResponse response, Model model) {
        response.setStatus("ORDER_NOT_FOUND".equals(failure.getCode()) ? 404 : 409);
        model.addAttribute("message", failure.getMessage());
        return "order/error";
    }

    @ExceptionHandler(AccessDeniedException.class)
    public String denied(HttpServletResponse response, Model model) {
        response.setStatus(403);
        model.addAttribute("message", "Bạn không có quyền tra cứu hoặc tài khoản đã bị khóa.");
        return "order/error";
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public String invalid(HttpServletResponse response, Model model) {
        response.setStatus(400);
        model.addAttribute("message", "Từ khóa tra cứu không hợp lệ; tối đa 100 ký tự.");
        return "order/error";
    }
}
