package vn.edu.oosd.beverageshop.combo;

import jakarta.persistence.Embeddable;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.JoinColumn;
import java.util.Objects;
import vn.edu.oosd.beverageshop.catalog.Beverage;

/** Đối tượng giá trị nhúng biểu diễn một đồ uống thành phần và số lượng đơn vị trong một combo. */
@Embeddable
public class ComboItem {
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "beverage_id", nullable = false)
    private Beverage beverage;
    private int units;

    protected ComboItem() {}

    public ComboItem(Beverage beverage, int units) {
        this.beverage = Objects.requireNonNull(beverage);
        if (units <= 0) throw new IllegalArgumentException("Số lượng thành phần phải là số nguyên dương");
        this.units = units;
    }

    public Beverage getBeverage() { return beverage; }
    public int getUnits() { return units; }

    public int requiredUnits(int count) {
        if (count <= 0) throw new IllegalArgumentException("Số combo phải là số nguyên dương");
        return Math.multiplyExact(units, count);
    }
}
