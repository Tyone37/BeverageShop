package vn.edu.oosd.beverageshop.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import javax.money.MonetaryAmount;
import org.salespointframework.catalog.Product;
import vn.edu.oosd.beverageshop.shared.Vnd;

/** Mô hình dùng chung để tích hợp phần danh mục của Nguyễn Thanh Tú. */
@Entity
public abstract class SellableItem extends Product {
    @Column(unique = true, length = 30)
    private String code;
    private boolean active = true;

    protected SellableItem() {}

    protected SellableItem(String code, String name, MonetaryAmount price) {
        super(requireText(name), Vnd.positive(price));
        this.code = ProductCode.normalize(code);
    }

    public String getCode() { return code; }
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
