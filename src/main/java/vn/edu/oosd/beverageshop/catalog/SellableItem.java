package vn.edu.oosd.beverageshop.catalog;

import jakarta.persistence.Entity;
import javax.money.MonetaryAmount;
import org.salespointframework.catalog.Product;
import vn.edu.oosd.beverageshop.shared.Vnd;

/** Lớp cha trừu tượng kế thừa {@link Product} cho mọi mặt hàng có thể bán (đồ uống lẻ và combo). */
@Entity
public abstract class SellableItem extends Product {
    private boolean active = true;

    protected SellableItem() {}

    protected SellableItem(String name, MonetaryAmount price) {
        super(requireText(name), Vnd.positive(price));
    }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public void changePrice(MonetaryAmount price) { setPrice(price); }

    @Override
    public SellableItem setPrice(MonetaryAmount price) {
        super.setPrice(Vnd.positive(price));
        return this;
    }

    protected static String requireText(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Thông tin không được để trống");
        return value.trim();
    }
}
