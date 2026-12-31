package vn.edu.oosd.beverageshop.inventory;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import org.salespointframework.catalog.Product.ProductIdentifier;

/** Tổng nhu cầu theo đồ uống, gồm cả mua lẻ và mọi combo trong giỏ. */
public record StockDemand(List<Requirement> entries) {
    public StockDemand {
        var merged = new LinkedHashMap<ProductIdentifier, Requirement>();
        for (Requirement entry : entries) {
            merged.merge(entry.beverageId(), entry, (left, right) -> new Requirement(
                    left.beverageId(), left.code(), left.name(), Math.addExact(left.units(), right.units())));
        }
        entries = merged.values().stream()
                .sorted(Comparator.comparing(Requirement::code).thenComparing(it -> it.beverageId().toString()))
                .toList();
    }

    public static StockDemand of(Collection<Requirement> entries) { return new StockDemand(List.copyOf(entries)); }

    public record Requirement(ProductIdentifier beverageId, String code, String name, int units) {
        public Requirement {
            Objects.requireNonNull(beverageId);
            Objects.requireNonNull(code);
            Objects.requireNonNull(name);
            if (units <= 0) throw new IllegalArgumentException("Nhu cầu xuất kho phải là số nguyên dương");
        }
    }
}
