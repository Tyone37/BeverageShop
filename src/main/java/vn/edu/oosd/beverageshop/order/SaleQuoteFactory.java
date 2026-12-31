package vn.edu.oosd.beverageshop.order;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.salespointframework.catalog.Product.ProductIdentifier;
import org.salespointframework.order.Cart;
import org.springframework.stereotype.Component;
import vn.edu.oosd.beverageshop.catalog.Beverage;
import vn.edu.oosd.beverageshop.catalog.SellableItem;
import vn.edu.oosd.beverageshop.catalog.SellableItemCatalog;
import vn.edu.oosd.beverageshop.combo.Combo;
import vn.edu.oosd.beverageshop.inventory.StockDemand;
import vn.edu.oosd.beverageshop.shared.BusinessException;
import vn.edu.oosd.beverageshop.shared.Vnd;

/** Đọc lại danh mục trong mỗi giao dịch; không tin Product đã nằm lâu trong Cart của phiên. */
@Component
class SaleQuoteFactory {
    private final SellableItemCatalog catalog;

    SaleQuoteFactory(SellableItemCatalog catalog) { this.catalog = catalog; }

    List<QuotedLine> offeredItems(String query) {
        var offered = new ArrayList<QuotedLine>();
        for (SellableItem product : catalog.search(query)) {
            try {
                validate(product);
            } catch (BusinessException unavailable) {
                if ("PRODUCT_INACTIVE".equals(unavailable.getCode())) continue;
                throw unavailable;
            }
            Cart single = new Cart();
            single.addOrUpdateItem(product, 1);
            offered.addAll(summarize(single).lines());
        }
        offered.sort(Comparator.comparing(QuotedLine::productName).thenComparing(QuotedLine::itemId));
        return List.copyOf(offered);
    }

    SellableItem current(ProductIdentifier id) {
        SellableItem item = catalog.findById(id)
                .orElseThrow(() -> new BusinessException("PRODUCT_NOT_FOUND", "Không tìm thấy mặt hàng " + id));
        validate(item);
        return item;
    }

    CartSummary summarize(Cart cart) {
        var lines = new ArrayList<QuotedLine>();
        var requirements = new ArrayList<StockDemand.Requirement>();
        BigDecimal total = BigDecimal.ZERO;
        for (var cartItem : cart) {
            int quantity = cartItem.getQuantity().getAmount().intValueExact();
            if (quantity <= 0) throw new IllegalArgumentException("Số lượng phải là số nguyên dương");
            SellableItem item = current(cartItem.getProduct().getId());
            var components = new ArrayList<QuotedLine.Component>();
            if (item instanceof Beverage beverage) {
                requirements.add(requirement(beverage, quantity));
            } else if (item instanceof Combo combo) {
                for (var component : combo.getItems()) {
                    Beverage beverage = component.getBeverage();
                    requirements.add(requirement(beverage, Math.multiplyExact(quantity, component.getUnits())));
                    components.add(new QuotedLine.Component(beverage.getId().toString(), beverage.getCode(),
                            beverage.getName(), component.getUnits()));
                }
                components.sort(Comparator.comparing(QuotedLine.Component::beverageId));
            } else {
                throw new BusinessException("UNSUPPORTED_PRODUCT", "Loại mặt hàng không được hỗ trợ");
            }
            QuotedLine line = new QuotedLine(item.getId().toString(), item.getName(), Vnd.amount(item.getPrice()),
                    quantity, components);
            lines.add(line);
            total = total.add(line.lineTotal());
        }
        lines.sort(Comparator.comparing(QuotedLine::itemId));
        return new CartSummary(lines, total, StockDemand.of(requirements));
    }

    private StockDemand.Requirement requirement(Beverage beverage, int quantity) {
        return new StockDemand.Requirement(beverage.getId(), beverage.getCode(), beverage.getName(), quantity);
    }

    private void validate(SellableItem item) {
        if (!item.isActive()) throw new BusinessException("PRODUCT_INACTIVE", "Mặt hàng đã ngừng bán: " + item.getName());
        Vnd.positive(item.getPrice());
        if (item instanceof Combo combo) {
            int units = 0;
            for (var component : combo.getItems()) {
                if (!component.getBeverage().isActive()) {
                    throw new BusinessException("PRODUCT_INACTIVE", "Combo chứa đồ uống đã ngừng bán: "
                            + component.getBeverage().getCode());
                }
                if (component.getUnits() <= 0) throw new IllegalArgumentException("Định lượng combo không hợp lệ");
                units = Math.addExact(units, component.getUnits());
            }
            if (units < 2) throw new IllegalArgumentException("Combo cần ít nhất hai đơn vị đồ uống");
        }
    }
}
