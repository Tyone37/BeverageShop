package vn.edu.oosd.beverageshop.order;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;
import org.salespointframework.order.Order;
import org.salespointframework.useraccount.UserAccount;

/** Bản ghi được tạo khi xem lại báo giá, trước giao dịch confirm để luôn có hàng CSDL có thể khóa. */
@Entity
@Table(name = "checkout_request")
public class CheckoutRequest {
    @Id
    private UUID requestKey;
    @Column(nullable = false, updatable = false)
    private UUID quoteVersion;
    // UserAccount của Salespoint có constructor private, không dùng runtime lazy proxy.
    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "seller_id", nullable = false, updatable = false)
    private UserAccount seller;
    @Lob @Column(nullable = false, updatable = false)
    private String quoteContent;
    @Column(nullable = false, updatable = false)
    private LocalDateTime expiresAt;
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", unique = true)
    private Order order;

    protected CheckoutRequest() {}

    CheckoutRequest(UserAccount seller, CartSummary quote, LocalDateTime issuedAt) {
        this.requestKey = UUID.randomUUID();
        this.quoteVersion = UUID.randomUUID();
        this.seller = seller;
        this.quoteContent = quote.contentVersion();
        this.expiresAt = issuedAt.plusMinutes(30);
    }

    public UUID getRequestKey() { return requestKey; }
    public UUID getQuoteVersion() { return quoteVersion; }
    public UserAccount getSeller() { return seller; }
    public String getQuoteContent() { return quoteContent; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public Order getOrder() { return order; }

    void complete(Order order) {
        if (this.order != null || !order.isCompleted()) throw new IllegalStateException("Mã xác nhận đã dùng hoặc đơn chưa hoàn tất");
        this.order = order;
    }

    void cancel(Order order) {
        if (this.order != null || !order.isCanceled()) throw new IllegalStateException("Mã xác nhận đã dùng hoặc đơn chưa hủy");
        this.order = order;
    }
}
