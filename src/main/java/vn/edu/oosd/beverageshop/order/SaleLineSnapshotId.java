package vn.edu.oosd.beverageshop.order;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

/** Khóa chính ghép {@code (order_id, item_id)} cho thực thể {@link SaleLineSnapshot}. */
@Embeddable
public class SaleLineSnapshotId implements Serializable {
    @Column(name = "order_id")
    private String orderId;
    @Column(name = "item_id")
    private String itemId;

    protected SaleLineSnapshotId() {}

    public SaleLineSnapshotId(String orderId, String itemId) {
        this.orderId = Objects.requireNonNull(orderId);
        this.itemId = Objects.requireNonNull(itemId);
    }

    public String getOrderId() { return orderId; }
    public String getItemId() { return itemId; }

    @Override
    public boolean equals(Object other) {
        return other instanceof SaleLineSnapshotId id && orderId.equals(id.orderId) && itemId.equals(id.itemId);
    }

    @Override
    public int hashCode() { return Objects.hash(orderId, itemId); }
}
