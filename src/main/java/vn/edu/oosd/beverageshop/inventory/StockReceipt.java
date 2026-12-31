package vn.edu.oosd.beverageshop.inventory;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import org.hibernate.annotations.Check;
import org.salespointframework.useraccount.UserAccount;
import vn.edu.oosd.beverageshop.catalog.Beverage;

/** Thực thể phiếu nhập hàng lưu đồ uống, người nhập, số lượng nhập và thời điểm nhập trên máy chủ. */
@Entity
@Table(name = "stock_receipt", indexes = @Index(columnList = "beverage_id,received_at"))
@Check(constraints = "quantity > 0")
public class StockReceipt {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long receiptId;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "beverage_id", nullable = false, updatable = false)
    private Beverage beverage;
    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "manager_id", nullable = false, updatable = false)
    private UserAccount manager;
    @Column(nullable = false, updatable = false)
    private int quantity;
    @Column(name = "received_at", nullable = false, updatable = false)
    private LocalDateTime receivedAt;

    protected StockReceipt() {}

    StockReceipt(Beverage beverage, UserAccount manager, int quantity, LocalDateTime receivedAt) {
        if (quantity <= 0) throw new IllegalArgumentException("Số lượng nhập phải là số nguyên dương");
        this.beverage = beverage;
        this.manager = manager;
        this.quantity = quantity;
        this.receivedAt = receivedAt;
    }

    public Long getReceiptId() { return receiptId; }
    public Beverage getBeverage() { return beverage; }
    public UserAccount getManager() { return manager; }
    public int getQuantity() { return quantity; }
    public LocalDateTime getReceivedAt() { return receivedAt; }
}
