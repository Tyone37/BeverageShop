package vn.edu.oosd.beverageshop.order;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.salespointframework.order.Order;
import org.salespointframework.order.OrderManagement;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.oosd.beverageshop.account.CurrentActor;
import vn.edu.oosd.beverageshop.shared.BusinessException;
import vn.edu.oosd.beverageshop.shared.Vnd;

/** DTO được tạo trong giao dịch, không đưa entity hoặc repository snapshot ra giao diện. */
@Service
@Transactional(readOnly = true)
@PreAuthorize("hasAnyRole('MANAGER', 'STAFF')")
public class OrderQueryService {
    private final OrderManagement<Order> orders;
    private final SaleLineSnapshotRepository snapshots;
    private final CurrentActor actor;
    private final UserAccountManagement users;
    private final OrderCancellationRepository cancellations;

    public OrderQueryService(OrderManagement<Order> orders, SaleLineSnapshotRepository snapshots,
                             CurrentActor actor, UserAccountManagement users, OrderCancellationRepository cancellations) {
        this.orders = orders; this.snapshots = snapshots; this.actor = actor; this.users = users;
        this.cancellations = cancellations;
    }

    public List<Summary> visibleOrders(String query) {
        var seller = actor.seller();
        String search = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        if (search.length() > 100) throw new IllegalArgumentException("Từ khóa tối đa 100 ký tự");
        // Lọc theo người bán tại nguồn trước khi đọc tổng tiền hoặc chuyển sang DTO.
        var visible = seller.hasRole(Role.of("MANAGER"))
                ? orders.findAll(Pageable.unpaged()).stream() : orders.findBy(seller).stream();
        return visible.map(this::summary)
                .filter(order -> search.isEmpty() || order.id().toLowerCase(Locale.ROOT).contains(search)
                        || order.seller().toLowerCase(Locale.ROOT).contains(search))
                .sorted(Comparator.comparing(Summary::createdAt).reversed().thenComparing(Summary::id))
                .toList();
    }

    public Detail detail(String id) {
        var seller = actor.seller();
        if (id == null || id.isBlank() || id.length() > 100) throw missing();
        Order order = orders.get(Order.OrderIdentifier.of(id)).orElseThrow(this::missing);
        if (!seller.hasRole(Role.of("MANAGER")) && !order.getUserAccountIdentifier().equals(seller.getId())) {
            // Cùng 404 với đơn không tồn tại, không tiết lộ thông tin đơn của người khác.
            throw missing();
        }
        var lines = snapshots.findByIdOrderId(order.getId().toString()).stream().map(line -> new Line(
                line.getProductName(), line.getUnitPrice(), line.getQuantity(),
                line.getComponents().stream().map(component -> new Component(component.getBeverageCode(),
                        component.getBeverageName(), component.getUnitsPerCombo())).toList()))
                .sorted(Comparator.comparing(Line::name)).toList();
        if (lines.size() != order.getOrderLines().stream().count()) {
            throw new BusinessException("ORDER_HISTORY_UNAVAILABLE", "Đơn hàng thiếu dữ liệu lịch sử; vui lòng liên hệ quản lý.");
        }
        var cancellation = cancellations.findById(order.getId().toString())
                .map(record -> new Cancellation(record.getReason(), record.getCanceledBy(), record.getCanceledAt())).orElse(null);
        return new Detail(summary(order), lines, order.isOpen(), cancellation);
    }

    /** Kỳ thống kê [start, end): không đếm lại đơn đúng 00:00 của kỳ tiếp theo. */
    @PreAuthorize("hasRole('MANAGER')")
    public List<Summary> completedOrders(LocalDateTime start, LocalDateTime end) {
        actor.manager();
        if (start == null || end == null || !start.isBefore(end)) {
            throw new IllegalArgumentException("Khoảng thời gian không hợp lệ");
        }
        return orders.findBy(org.salespointframework.time.Interval.from(start).to(end)).stream()
                .filter(Order::isCompleted)
                .filter(order -> !order.getDateCreated().isBefore(start) && order.getDateCreated().isBefore(end))
                .map(this::summary)
                .sorted(Comparator.comparing(Summary::createdAt).thenComparing(Summary::id)).toList();
    }

    private Summary summary(Order order) {
        String seller = users.get(order.getUserAccountIdentifier()).map(user -> user.getUsername())
                .orElse(order.getUserAccountIdentifier().toString());
        String status = switch (order.getOrderStatus().name()) {
            case "OPEN" -> "Đã tạo";
            case "PAID" -> "Đã thanh toán";
            case "COMPLETED" -> "Hoàn tất";
            case "CANCELED", "CANCELLED" -> "Đã hủy";
            default -> order.getOrderStatus().name();
        };
        return new Summary(order.getId().toString(), order.getDateCreated(), seller, status, Vnd.amount(order.getTotal()));
    }

    private BusinessException missing() { return new BusinessException("ORDER_NOT_FOUND", "Không tìm thấy đơn hàng trong phạm vi bạn được xem."); }

    public record Summary(String id, LocalDateTime createdAt, String seller, String status, BigDecimal total) {}
    public record Detail(Summary order, List<Line> lines, boolean cancellable, Cancellation cancellation) {}
    public record Cancellation(String reason, String canceledBy, LocalDateTime canceledAt) {}
    public record Line(String name, BigDecimal unitPrice, int quantity, List<Component> components) {
        public BigDecimal total() { return unitPrice.multiply(BigDecimal.valueOf(quantity)); }
    }
    public record Component(String code, String name, int unitsPerCombo) {}
}
