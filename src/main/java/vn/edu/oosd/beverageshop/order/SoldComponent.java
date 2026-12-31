package vn.edu.oosd.beverageshop.order;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Value object lịch sử: không đọc tên hoặc định lượng từ combo hiện tại. */
@Embeddable
public class SoldComponent {
    @Column(name = "beverage_code", nullable = false, updatable = false, length = 30)
    private String beverageCode;
    @Column(nullable = false, updatable = false)
    private String beverageName;
    @Column(nullable = false, updatable = false)
    private int unitsPerCombo;

    protected SoldComponent() {}

    SoldComponent(QuotedLine.Component component) {
        this.beverageCode = component.code();
        this.beverageName = component.name();
        this.unitsPerCombo = component.unitsPerCombo();
    }

    public String getBeverageCode() { return beverageCode; }
    public String getBeverageName() { return beverageName; }
    public int getUnitsPerCombo() { return unitsPerCombo; }
}
