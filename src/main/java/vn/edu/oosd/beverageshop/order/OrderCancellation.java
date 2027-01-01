package vn.edu.oosd.beverageshop.order;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import org.salespointframework.order.Order;

/** Dấu vết hủy được lưu cùng giao dịch chuyển trạng thái, không phụ thuộc event trong bộ nhớ. */
@Entity
@Table(name = "order_cancellation")
public class OrderCancellation {
    @Id
    @Column(length = 100)
    private String orderId;
    @OneToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "order_ref", nullable = false, unique = true, updatable = false)
    private Order order;
    @Column(nullable = false, length = 255, updatable = false)
    private String reason;
    @Column(nullable = false, updatable = false)
    private String canceledBy;
    @Column(nullable = false, updatable = false)
    private LocalDateTime canceledAt;

    protected OrderCancellation() {}

    OrderCancellation(Order order, String reason, String canceledBy, LocalDateTime canceledAt) {
        this.orderId = order.getId().toString(); this.order = order;
        this.reason = reason; this.canceledBy = canceledBy; this.canceledAt = canceledAt;
    }

    public String getReason() { return reason; }
    public String getCanceledBy() { return canceledBy; }
    public LocalDateTime getCanceledAt() { return canceledAt; }
}
