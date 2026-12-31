package vn.edu.oosd.beverageshop.statistics;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.IntStream;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.oosd.beverageshop.account.CurrentActor;
import vn.edu.oosd.beverageshop.order.OrderQueryService;

/** Dịch vụ tổng hợp số đơn hoàn tất và doanh thu theo ngày/tháng chỉ từ các đơn ở trạng thái COMPLETED (BR-18). */
@Service
@Transactional(readOnly = true)
@PreAuthorize("hasRole('MANAGER')")
public class StatisticsService {
    private final OrderQueryService queries;
    private final CurrentActor actor;

    public StatisticsService(OrderQueryService queries, CurrentActor actor) { this.queries = queries; this.actor = actor; }

    public Report dailyRevenue(LocalDate date) {
        actor.manager();
        validate(date);
        var orders = queries.completedOrders(date.atStartOfDay(), date.plusDays(1).atStartOfDay());
        return new Report(orders.size(), total(orders), List.of(new Day(date, orders.size(), total(orders))), orders);
    }

    public Report monthlyRevenue(YearMonth month) {
        actor.manager();
        if (month == null) throw new IllegalArgumentException("Chọn tháng thống kê");
        validate(month.atDay(1));
        var orders = queries.completedOrders(month.atDay(1).atStartOfDay(), month.plusMonths(1).atDay(1).atStartOfDay());
        var byDay = orders.stream().collect(java.util.stream.Collectors.groupingBy(order -> order.createdAt().toLocalDate()));
        var days = IntStream.rangeClosed(1, month.lengthOfMonth()).mapToObj(number -> {
            LocalDate date = month.atDay(number);
            var sold = byDay.getOrDefault(date, List.of());
            return new Day(date, sold.size(), total(sold));
        }).toList();
        return new Report(orders.size(), total(orders), days, orders);
    }

    private void validate(LocalDate date) {
        if (date == null || date.getYear() < 1900 || date.getYear() > 9998) {
            throw new IllegalArgumentException("Chọn ngày/tháng hợp lệ trong năm 1900–9998");
        }
    }

    private BigDecimal total(List<OrderQueryService.Summary> orders) {
        return orders.stream().map(OrderQueryService.Summary::total).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public record Day(LocalDate date, long count, BigDecimal revenue) {}
    public record Report(long count, BigDecimal revenue, List<Day> days, List<OrderQueryService.Summary> orders) {}
}
