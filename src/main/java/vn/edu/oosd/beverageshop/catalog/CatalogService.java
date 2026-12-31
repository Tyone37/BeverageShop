package vn.edu.oosd.beverageshop.catalog;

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
import vn.edu.oosd.beverageshop.inventory.InventoryService;
import vn.edu.oosd.beverageshop.shared.BusinessException;
import vn.edu.oosd.beverageshop.shared.Vnd;

/** Dịch vụ nghiệp vụ quản lý danh mục đồ uống và khởi tạo bản ghi tồn kho ban đầu bằng 0 khi tạo sản phẩm mới. */
@Service
@Validated
@Transactional
@PreAuthorize("hasRole('MANAGER')")
public class CatalogService {
    private final BeverageCatalog beverages;
    private final SellableItemCatalog products;
    private final CurrentActor actor;
    private final InventoryService inventory;

    public CatalogService(BeverageCatalog beverages, SellableItemCatalog products,
                          CurrentActor actor, InventoryService inventory) {
        this.products = products;
        this.beverages = beverages;
        this.actor = actor;
        this.inventory = inventory;
    }

    public record Form(String code, @NotBlank @Size(max = 255) String name,
                       @NotNull BeverageType type, @NotBlank @Size(max = 100) String brand,
                       @NotNull @Positive Integer volumeMl, @NotNull PackagingType packaging,
                       @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal price,
                       @NotNull Boolean active) {}

    public record Details(String itemId, String code, String name, BeverageType type, String brand,
                          int volumeMl, PackagingType packaging, BigDecimal price, boolean active) {
        public static Details of(Beverage b) {
            return new Details(b.getId().toString(), b.getCode(), b.getName(), b.getType(), b.getBrand(),
                    b.getVolumeMl(), b.getPackaging(), Vnd.amount(b.getPrice()), b.isActive());
        }
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER','STAFF')")
    public List<Details> search(String query) {
        actor.seller();
        return beverages.search(query).stream().map(Details::of).toList();
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER','STAFF')")
    public Details findBeverage(String id) {
        actor.seller();
        return Details.of(load(id));
    }

    private Beverage load(String id) {
        return beverages.findById(ProductIdentifier.of(id))
                .orElseThrow(() -> new BusinessException("PRODUCT_NOT_FOUND", "Không tìm thấy đồ uống"));
    }

    public Details create(@Valid Form form) {
        actor.manager();
        String code = ProductCode.normalize(form.code());
        Beverage beverage = new Beverage(code, form.name(), Money.of(form.price(), "VND"),
                form.type(), form.brand(), form.volumeMl(), form.packaging());
        beverage.setActive(form.active());
        beverage = products.insert(beverage);
        inventory.initialize(beverage);
        return Details.of(beverage);
    }

    public Details update(String id, @Valid Form form) {
        actor.manager();
        Beverage beverage = load(id);
        ProductCode.checkUnchanged(beverage.getCode(), form.code());
        beverage.describe(form.type(), form.brand(), form.volumeMl(), form.packaging());
        beverage.setName(form.name().strip());
        beverage.changePrice(Money.of(form.price(), "VND"));
        beverage.setActive(form.active());
        return Details.of(beverages.save(beverage));
    }

    public Details updatePrice(String id, @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal price) {
        actor.manager();
        Beverage beverage = load(id);
        beverage.changePrice(Money.of(price, "VND"));
        return Details.of(beverages.save(beverage));
    }

    public Details setActive(String id, boolean active) {
        actor.manager();
        Beverage beverage = load(id);
        beverage.setActive(active);
        return Details.of(beverages.save(beverage));
    }
}
