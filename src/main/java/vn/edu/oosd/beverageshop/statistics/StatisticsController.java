package vn.edu.oosd.beverageshop.statistics;

import jakarta.servlet.http.HttpServletResponse;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.DateTimeException;
import org.salespointframework.time.BusinessTime;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import vn.edu.oosd.beverageshop.account.CurrentActor;

/** Controller MVC phục vụ màn hình báo cáo thống kê doanh thu theo ngày và tháng cho quản lý. */
@Controller
@RequestMapping("/statistics")
public class StatisticsController {
    private final StatisticsService statistics;
    private final CurrentActor actor;
    private final BusinessTime time;
    public StatisticsController(StatisticsService statistics, CurrentActor actor, BusinessTime time) {
        this.statistics = statistics; this.actor = actor; this.time = time;
    }

    @GetMapping
    public String report(@RequestParam(defaultValue = "day") String period,
                         @RequestParam(required = false) String date, @RequestParam(required = false) String month,
                         Model model, HttpServletResponse response) {
        actor.manager();
        LocalDate today = time.getTime().toLocalDate();
        String selectedDate = date == null ? today.toString() : date;
        String selectedMonth = month == null ? YearMonth.from(today).toString() : month;
        model.addAttribute("period", period); model.addAttribute("date", selectedDate); model.addAttribute("month", selectedMonth);
        try {
            if ("day".equals(period)) {
                model.addAttribute("report", statistics.dailyRevenue(LocalDate.parse(selectedDate)));
                model.addAttribute("label", "Ngày " + LocalDate.parse(selectedDate).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
            } else if ("month".equals(period)) {
                model.addAttribute("report", statistics.monthlyRevenue(YearMonth.parse(selectedMonth)));
                model.addAttribute("label", "Tháng " + YearMonth.parse(selectedMonth).format(java.time.format.DateTimeFormatter.ofPattern("MM/yyyy")));
            } else throw new IllegalArgumentException("Kỳ không hợp lệ");
        } catch (DateTimeException | IllegalArgumentException failure) {
            response.setStatus(400);
            model.addAttribute("error", "Chọn kỳ ngày hoặc tháng và nhập ngày/tháng hợp lệ (năm 1900–9998).");
        }
        return "statistics/report";
    }

    @ExceptionHandler(AccessDeniedException.class)
    public String denied(HttpServletResponse response, Model model) {
        response.setStatus(403);
        model.addAttribute("message", "Chỉ quản lý đang hoạt động được xem thống kê doanh thu.");
        return "account/error";
    }
}
