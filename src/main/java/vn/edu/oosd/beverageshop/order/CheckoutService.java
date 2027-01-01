package vn.edu.oosd.beverageshop.order;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.UUID;
import org.salespointframework.catalog.Product.ProductIdentifier;
import org.salespointframework.order.Cart;
import org.salespointframework.order.Order;
import org.salespointframework.order.OrderManagement;
import org.salespointframework.payment.Cash;
import org.salespointframework.time.BusinessTime;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.oosd.beverageshop.account.CurrentActor;
import vn.edu.oosd.beverageshop.inventory.InventoryService;
import vn.edu.oosd.beverageshop.shared.BusinessException;
import vn.edu.oosd.beverageshop.shared.Vnd;

/** Facade của UC-03: mọi thay đổi CSDL trong confirm cùng thành công hoặc cùng rollback. */
@Service
@Transactional
@PreAuthorize("hasAnyRole('MANAGER', 'STAFF')")
public class CheckoutService {
    private final CurrentActor actor;
    private final SaleQuoteFactory quotes;
    private final InventoryService inventory;
    private final OrderManagement<Order> orders;
    private final CheckoutRequestRepository requests;
    private final SaleLineSnapshotRepository snapshots;
    private final BusinessTime time;
    private final OrderCancellationService cancellation;

    public CheckoutService(CurrentActor actor, SaleQuoteFactory quotes, InventoryService inventory,
                           OrderManagement<Order> orders, CheckoutRequestRepository requests,
                           SaleLineSnapshotRepository snapshots, BusinessTime time, OrderCancellationService cancellation) {
        this.actor = actor;
        this.quotes = quotes;
        this.inventory = inventory;
        this.orders = orders;
        this.requests = requests;
        this.snapshots = snapshots;
        this.time = time;
        this.cancellation = cancellation;
    }

    public SaleQuote review(Cart cart) {
        var seller = actor.seller();
        requireNotEmpty(cart);
        CartSummary summary = quotes.summarize(cart);
        CheckoutRequest request = requests.saveAndFlush(new CheckoutRequest(seller, summary, time.getTime()));
        return new SaleQuote(request.getRequestKey(), request.getQuoteVersion(), summary.lines(),
                summary.total(), request.getExpiresAt());
    }

    public CheckoutResult confirm(Cart cart, UUID requestKey, UUID quoteVersion) {
        return finish(cart, requestKey, quoteVersion, null);
    }

    /** Hủy trước thanh toán: lưu OPEN và snapshot rồi chuyển CANCELED trong cùng giao dịch. */
    public CheckoutResult cancel(Cart cart, UUID requestKey, UUID quoteVersion, String reason) {
        return finish(cart, requestKey, quoteVersion, OrderCancellationService.validReason(reason));
    }

    private CheckoutResult finish(Cart cart, UUID requestKey, UUID quoteVersion, String cancellationReason) {
        var seller = actor.seller();
        CheckoutRequest request = requests.findForUpdate(requestKey)
                .orElseThrow(() -> new BusinessException("INVALID_CHECKOUT", "Mã xác nhận không tồn tại; hãy xem lại giỏ hàng"));
        if (!request.getSeller().getId().equals(seller.getId())) {
            throw new AccessDeniedException("Mã xác nhận thuộc người bán khác");
        }
        if (!request.getQuoteVersion().equals(quoteVersion)) {
            throw new BusinessException("INVALID_CHECKOUT", "Phiên bản báo giá không hợp lệ");
        }
        // Kiểm tra trước giỏ rỗng: retry sau khi controller đã xóa giỏ vẫn trả cùng đơn.
        if (request.getOrder() != null) {
            Order previous = request.getOrder();
            if (cancellationReason == null ? !previous.isCompleted() : !previous.isCanceled()) {
                throw new BusinessException("ORDER_NOT_CANCELABLE", "Đơn đã được xử lý bằng thao tác khác; hãy xem lịch sử đơn hàng");
            }
            return result(previous, true);
        }
        if (!time.getTime().isBefore(request.getExpiresAt())) {
            throw new BusinessException("QUOTE_EXPIRED", "Báo giá đã hết hạn; hãy xem lại giỏ hàng");
        }
        requireNotEmpty(cart);
        CartSummary verified = quotes.summarize(cart);
        if (!request.getQuoteContent().equals(verified.contentVersion())) {
            throw new BusinessException("QUOTE_CHANGED", "Giỏ hàng, giá hoặc thành phần vừa thay đổi; cần xác nhận báo giá mới");
        }
        if (cancellationReason == null) inventory.ensureAvailable(verified.stockDemand());

        // Chỉ dùng Product vừa đọc từ CSDL để tạo OrderLine, không dùng Product cũ trong Cart phiên.
        Cart verifiedCart = new Cart();
        for (var line : verified.lines()) {
            verifiedCart.addOrUpdateItem(quotes.current(ProductIdentifier.of(line.itemId())), line.quantity());
        }
        Order order = new BeverageOrder(seller.getId());
        verifiedCart.addItemsTo(order);
        order.setPaymentMethod(Cash.CASH);
        order = orders.save(order);
        var saleLines = new ArrayList<SaleLineSnapshot>();
        for (var line : verified.lines()) {
            var product = quotes.current(ProductIdentifier.of(line.itemId()));
            var orderLine = order.getOrderLines(product).stream().findFirst().orElseThrow();
            saleLines.add(new SaleLineSnapshot(order, product, orderLine, line));
        }
        snapshots.saveAllAndFlush(saleLines);
        if (cancellationReason != null) {
            cancellation.cancelOpen(order, cancellationReason);
            request.cancel(order);
            requests.saveAndFlush(request);
            return result(order, false);
        }
        if (!orders.payOrder(order)) {
            throw new BusinessException("PAYMENT_FAILED", "Thanh toán tiền mặt mô phỏng thất bại");
        }
        inventory.deduct(verified.stockDemand());
        orders.completeOrder(order);
        request.complete(order);
        requests.saveAndFlush(request);
        // Không xóa Cart trong giao dịch: caller chỉ xóa sau khi Spring commit thành công.
        return result(order, false);
    }

    private void requireNotEmpty(Cart cart) {
        if (cart == null || cart.isEmpty()) throw new BusinessException("EMPTY_CART", "Giỏ hàng đang trống");
    }

    private CheckoutResult result(Order order, boolean replayed) {
        return new CheckoutResult(order.getId().toString(), order.getOrderStatus().name(), Vnd.amount(order.getTotal()), replayed);
    }

    public record CheckoutResult(String orderId, String status, BigDecimal total, boolean replayed) {}
}
