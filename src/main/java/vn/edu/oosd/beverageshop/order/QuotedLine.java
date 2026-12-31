package vn.edu.oosd.beverageshop.order;

import java.math.BigDecimal;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonProperty;

public record QuotedLine(String itemId, String productName, BigDecimal unitPrice, int quantity,
                         List<Component> components) {
    public QuotedLine { components = List.copyOf(components); }

    @JsonProperty("lineTotal")
    public BigDecimal lineTotal() { return unitPrice.multiply(BigDecimal.valueOf(quantity)); }

    public record Component(String beverageId, String code, String name, int unitsPerCombo) {}
}
