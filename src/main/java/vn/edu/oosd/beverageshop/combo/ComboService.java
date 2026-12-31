package vn.edu.oosd.beverageshop.combo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import org.javamoney.moneta.Money;
import org.salespointframework.catalog.Product.ProductIdentifier;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import vn.edu.oosd.beverageshop.account.CurrentActor;
import vn.edu.oosd.beverageshop.catalog.*;
import vn.edu.oosd.beverageshop.shared.BusinessException;
import vn.edu.oosd.beverageshop.shared.Vnd;

/** Dịch vụ nghiệp vụ quản lý combo đồ uống, kiểm tra điều kiện thành phần đang bán và tổng định lượng hợp lệ. */
@Service
@Validated
@Transactional
@PreAuthorize("hasRole('MANAGER')")
public class ComboService {
    private final ComboCatalog combos;
    private final BeverageCatalog beverages;
    private final SellableItemCatalog products;
    private final CurrentActor actor;

    public ComboService(ComboCatalog combos, BeverageCatalog beverages, SellableItemCatalog products,
                        CurrentActor actor) {
        this.combos = combos;
        this.beverages = beverages;
        this.products = products;
        this.actor = actor;
    }

    public record Component(@NotBlank String beverageId, @NotNull @Positive Integer units) {}
    public record Form(String code, @NotBlank @Size(max = 255) String name,
                       @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal price,
                       @NotNull Boolean active, @NotEmpty List<@NotNull @Valid Component> items) {}

    public record Line(String beverageId, String code, String name, int units, boolean active) {}
    public record Details(String itemId, String code, String name, BigDecimal price, boolean active,
                          boolean available, List<Line> items) {
        public static Details of(Combo combo, String code) {
            var lines = combo.getItems().stream().map(item -> {
                Beverage b = item.getBeverage();
                return new Line(b.getId().toString(), b.getCode(), b.getName(), item.getUnits(), b.isActive());
            }).toList();
            return new Details(combo.getId().toString(), code, combo.getName(),
                    Vnd.amount(combo.getPrice()), combo.isActive(), combo.isAvailable(), lines);
        }
    }

    private Combo find(String id) {
        return combos.findById(ProductIdentifier.of(id))
                .orElseThrow(() -> new BusinessException("PRODUCT_NOT_FOUND", "Không tìm thấy combo"));
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER','STAFF')")
    public List<Details> search(String query) {
        actor.seller();
        return combos.matches(query == null ? "" : query.strip()).stream()
                .map(match -> Details.of(match.combo(), match.code())).toList();
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER','STAFF')")
    public Details getDetails(String id) {
        actor.seller();
        return Details.of(find(id), combos.lookupCode(id));
    }

    public Details saveCombo(@Valid Form form) {
        actor.manager();
        String code = ProductCode.normalize(form.code());
        if (products.existsByCodeIgnoreCase(code)) throw ProductCode.duplicate();
        Combo combo = new Combo(form.name(), Money.of(form.price(), "VND"), resolve(form));
        combo.setActive(form.active());
        return Details.of(combos.insert(combo, code), code);
    }

    public Details update(String id, @Valid Form form) {
        actor.manager();
        Combo combo = find(id);
        String code = combos.lookupCode(id);
        ProductCode.checkUnchanged(code, form.code());
        combo.replaceItems(resolve(form));
        combo.setName(form.name().strip());
        combo.changePrice(Money.of(form.price(), "VND"));
        combo.setActive(form.active());
        return Details.of(combo, code);
    }

    public Details setActive(String id, boolean active) {
        actor.manager();
        Combo combo = find(id);
        if (active) combo.getItems().forEach(item -> requireActive(item.getBeverage()));
        combo.setActive(active);
        return Details.of(combo, combos.lookupCode(id));
    }

    private List<ComboItem> resolve(Form form) {
        if (form.items().stream().map(Component::beverageId).distinct().count() != form.items().size()) {
            throw new BusinessException("DUPLICATE_COMPONENT", "Hãy gộp số lượng đồ uống trùng vào một dòng");
        }
        long total = form.items().stream().mapToLong(Component::units).sum();
        if (total < 2 || total > Integer.MAX_VALUE) {
            throw new BusinessException("INVALID_UNITS", "Combo cần từ 2 đến 2147483647 đơn vị đồ uống");
        }
        return form.items().stream().map(line -> {
            Beverage beverage = beverages.findById(ProductIdentifier.of(line.beverageId()))
                    .orElseThrow(() -> new BusinessException("PRODUCT_NOT_FOUND", "Không tìm thấy đồ uống thành phần"));
            requireActive(beverage);
            return new ComboItem(beverage, line.units());
        }).toList();
    }

    private void requireActive(Beverage beverage) {
        if (!beverage.isActive()) {
            throw new BusinessException("PRODUCT_INACTIVE", "Đồ uống đã ngừng bán: " + beverage.getCode());
        }
    }
}
