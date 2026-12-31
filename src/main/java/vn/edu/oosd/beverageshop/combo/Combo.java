package vn.edu.oosd.beverageshop.combo;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.UniqueConstraint;
import java.util.ArrayList;
import java.util.List;
import javax.money.MonetaryAmount;
import vn.edu.oosd.beverageshop.catalog.Beverage;
import vn.edu.oosd.beverageshop.catalog.SellableItem;

/** Thực thể combo đồ uống kế thừa {@link SellableItem}, gồm danh sách {@link ComboItem} với tổng từ hai đơn vị đồ uống trở lên. */
@Entity
public class Combo extends SellableItem {
    @ElementCollection
    @org.hibernate.annotations.BatchSize(size = 32)
    @CollectionTable(name = "combo_item", joinColumns = @JoinColumn(name = "combo_id"),
            uniqueConstraints = @UniqueConstraint(columnNames = {"combo_id", "beverage_id"}))
    private List<ComboItem> items = new ArrayList<>();

    protected Combo() {}

    public Combo(String name, MonetaryAmount price, List<ComboItem> items) {
        super(name, price);
        replaceItems(items);
    }

    public boolean isAvailable() {
        return isActive() && items.stream().allMatch(item -> item.getBeverage().isActive());
    }

    public List<ComboItem> getItems() { return List.copyOf(items); }

    public void addItem(Beverage beverage, int units) {
        var replacement = new ArrayList<>(items);
        replacement.add(new ComboItem(beverage, units));
        replaceItems(replacement);
    }

    public int totalUnits() {
        return totalUnits(items);
    }

    private static int totalUnits(List<ComboItem> lines) {
        return lines.stream().mapToInt(ComboItem::getUnits).reduce(0, Math::addExact);
    }

    public void validate() {
        validateItems(items);
    }

    private static void validateItems(List<ComboItem> lines) {
        if (lines == null || lines.stream().anyMatch(i -> i == null || i.getUnits() <= 0)) {
            throw new IllegalArgumentException("Số lượng thành phần phải là số nguyên dương");
        }
        if (lines.stream().map(i -> i.getBeverage().getId()).distinct().count() != lines.size()) {
            throw new IllegalArgumentException("Mỗi đồ uống chỉ xuất hiện một lần trong định lượng combo");
        }
        if (totalUnits(lines) < 2) throw new IllegalArgumentException("Combo cần ít nhất hai đơn vị đồ uống");
    }

    public void replaceItems(List<ComboItem> replacement) {
        validateItems(replacement);
        this.items.clear();
        this.items.addAll(replacement);
    }
}
