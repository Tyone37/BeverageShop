package vn.edu.oosd.beverageshop.order;

import java.math.BigDecimal;
import java.util.List;
import vn.edu.oosd.beverageshop.inventory.StockDemand;

public record CartSummary(List<QuotedLine> lines, BigDecimal total, StockDemand stockDemand) {
    public CartSummary { lines = List.copyOf(lines); }

    /** So sánh nội dung chính xác, không dùng dữ liệu giá/tổng tiền do trình duyệt gửi. */
    public String contentVersion() {
        var content = new StringBuilder();
        for (var line : lines) {
            field(content, line.itemId());
            field(content, line.productName());
            field(content, line.unitPrice().toPlainString());
            field(content, Integer.toString(line.quantity()));
            field(content, Integer.toString(line.components().size()));
            for (var component : line.components()) {
                field(content, component.beverageId());
                field(content, component.code());
                field(content, component.name());
                field(content, Integer.toString(component.unitsPerCombo()));
            }
        }
        return content.toString();
    }

    private static void field(StringBuilder result, String value) {
        result.append(value.length()).append(':').append(value);
    }
}
