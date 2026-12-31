package vn.edu.oosd.beverageshop.order;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.Check;
import org.salespointframework.catalog.Product;
import org.salespointframework.order.Order;
import org.salespointframework.order.OrderLine;

/** Thực thể lưu ảnh chụp tên, đơn giá, số lượng và thành phần combo tại thời điểm bán nhằm bảo toàn lịch sử (BR-08). */
@Entity
@Table(name = "sale_line_snapshot")
@Check(constraints = "unit_price > 0 and quantity > 0")
public class SaleLineSnapshot {
    @EmbeddedId
    private SaleLineSnapshotId id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", insertable = false, updatable = false)
    private Order order;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "item_id", insertable = false, updatable = false)
    private Product item;
    // OrderLine của Salespoint cũng không hỗ trợ runtime lazy proxy.
    @OneToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "order_line_id", unique = true, nullable = false, updatable = false)
    private OrderLine orderLine;
    @Column(nullable = false, updatable = false)
    private String productName;
    @Column(name = "unit_price", nullable = false, updatable = false, precision = 19, scale = 2)
    private BigDecimal unitPrice;
    @Column(nullable = false, updatable = false)
    private int quantity;
    @ElementCollection
    @CollectionTable(name = "sold_component", joinColumns = {
            @JoinColumn(name = "order_id", referencedColumnName = "order_id"),
            @JoinColumn(name = "item_id", referencedColumnName = "item_id")},
            uniqueConstraints = @UniqueConstraint(columnNames = {"order_id", "item_id", "beverage_code"}))
    private List<SoldComponent> components = new ArrayList<>();

    protected SaleLineSnapshot() {}

    SaleLineSnapshot(Order order, Product item, OrderLine orderLine, QuotedLine quote) {
        this.id = new SaleLineSnapshotId(order.getId().toString(), item.getId().toString());
        this.order = order;
        this.item = item;
        this.orderLine = orderLine;
        this.productName = quote.productName();
        this.unitPrice = quote.unitPrice();
        this.quantity = quote.quantity();
        this.components = quote.components().stream().map(SoldComponent::new).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    }

    public SaleLineSnapshotId getId() { return id; }
    public String getProductName() { return productName; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public int getQuantity() { return quantity; }
    public List<SoldComponent> getComponents() { return List.copyOf(components); }
}
