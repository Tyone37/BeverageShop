package vn.edu.oosd.beverageshop.combo;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.UniqueConstraint;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import javax.money.MonetaryAmount;
import vn.edu.oosd.beverageshop.catalog.SellableItem;

@Entity
public class Combo extends SellableItem {
    @ElementCollection
    @org.hibernate.annotations.BatchSize(size = 32)
    @CollectionTable(name = "combo_item", joinColumns = @JoinColumn(name = "combo_id"),
            uniqueConstraints = @UniqueConstraint(columnNames = {"combo_id", "beverage_id"}))
    private List<ComboItem> items = new ArrayList<>();

    protected Combo() {}

    public Combo(String name, MonetaryAmount price, List<ComboItem> items) {
        this("CB-" + java.util.UUID.randomUUID().toString().substring(0, 24), name, price, items);
    }

    public Combo(String code, String name, MonetaryAmount price, List<ComboItem> items) {
        super(code, name, price);
        replaceItems(items);
    }

    public boolean isAvailable() {
        return isActive() && items.stream().allMatch(item -> item.getBeverage().isActive());
    }

    public List<ComboItem> getItems() { return List.copyOf(items); }

    public void replaceItems(List<ComboItem> replacement) {
        if (replacement == null) throw new IllegalArgumentException("Combo phải có thành phần");
        int units = 0;
        var identifiers = new HashSet<>();
        for (ComboItem item : replacement) {
            if (item == null || !identifiers.add(item.getBeverage().getId())) {
                throw new IllegalArgumentException("Mỗi đồ uống chỉ xuất hiện một lần trong định lượng combo");
            }
            units = Math.addExact(units, item.getUnits());
        }
        if (units < 2) throw new IllegalArgumentException("Combo cần ít nhất hai đơn vị đồ uống");
        this.items.clear();
        this.items.addAll(replacement);
    }
}
