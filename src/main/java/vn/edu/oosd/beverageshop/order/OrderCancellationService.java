package vn.edu.oosd.beverageshop.order;

import jakarta.persistence.EntityManager;
import org.salespointframework.order.Order;
import org.salespointframework.order.OrderManagement;
import org.salespointframework.useraccount.Role;
import org.salespointframework.time.BusinessTime;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import vn.edu.oosd.beverageshop.account.CurrentActor;
import vn.edu.oosd.beverageshop.shared.BusinessException;
import vn.edu.oosd.beverageshop.shared.Vnd;

/** BR-10: chỉ hủy OPEN; nhân viên hủy đơn của mình, quản lý hủy trong toàn hệ thống. */
@Service
@Transactional
@PreAuthorize("hasAnyRole('MANAGER', 'STAFF')")
public class OrderCancellationService {
    private final CurrentActor actor;
    private final OrderManagement<Order> orders;
    private final EntityManager entities;
    private final OrderCancellationRepository cancellations;
    private final BusinessTime time;

    public OrderCancellationService(CurrentActor actor, OrderManagement<Order> orders, EntityManager entities,
                                    OrderCancellationRepository cancellations, BusinessTime time) {
        this.actor = actor; this.orders = orders; this.entities = entities;
        this.cancellations = cancellations; this.time = time;
    }

    // Refresh sau khi chờ khóa phải đọc trạng thái vừa commit, kể cả MySQL mặc định REPEATABLE_READ.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CheckoutService.CheckoutResult cancel(String id, String reason) {
        var seller = actor.seller();
        String explanation = validReason(reason);
        if (id == null || id.isBlank() || id.length() > 100) throw missing();
        Order order = orders.get(Order.OrderIdentifier.of(id)).orElseThrow(OrderCancellationService::missing);
        if (!seller.hasRole(Role.of("MANAGER")) && !order.getUserAccountIdentifier().equals(seller.getId())) throw missing();
        // Khóa đúng hàng gốc, tránh follow-on lock khi refresh aggregate Salespoint có khóa nhúng.
        // Cú pháp FOR UPDATE dùng được trên cả H2 và MySQL mà dự án hỗ trợ.
        entities.createNativeQuery("select order_id from orders where order_id = :id for update", String.class)
                .setParameter("id", id).getSingleResult();
        entities.refresh(order);
        boolean replayed = order.isCanceled();
        if (!replayed) cancelOpen(order, explanation);
        return new CheckoutService.CheckoutResult(order.getId().toString(), order.getOrderStatus().name(),
                Vnd.amount(order.getTotal()), replayed);
    }

    static String validReason(String reason) {
        if (reason == null || reason.isBlank() || reason.length() > 255) {
            throw new IllegalArgumentException("Lý do hủy phải có từ 1 đến 255 ký tự");
        }
        return reason.strip();
    }

    void cancelOpen(Order order, String reason) {
        var seller = actor.seller();
        if (!seller.hasRole(Role.of("MANAGER")) && !order.getUserAccountIdentifier().equals(seller.getId())) throw missing();
        if (!order.isOpen()) throw new BusinessException("ORDER_NOT_CANCELABLE", "Chỉ được hủy đơn OPEN chưa thanh toán");
        if (!orders.cancelOrder(order, reason) || !order.isCanceled()) {
            throw new IllegalStateException("Không thể lưu trạng thái hủy đơn");
        }
        cancellations.saveAndFlush(new OrderCancellation(order, reason, seller.getUsername(), time.getTime()));
    }

    private static BusinessException missing() {
        return new BusinessException("ORDER_NOT_FOUND", "Không tìm thấy đơn hàng trong phạm vi bạn được xem");
    }
}
