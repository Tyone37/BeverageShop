package vn.edu.oosd.beverageshop.bootstrap;

import java.util.List;
import org.javamoney.moneta.Money;
import org.salespointframework.core.DataInitializer;
import org.salespointframework.inventory.UniqueInventoryItem;
import org.salespointframework.quantity.Quantity;
import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.oosd.beverageshop.catalog.*;
import vn.edu.oosd.beverageshop.combo.*;
import vn.edu.oosd.beverageshop.inventory.BeverageInventory;

/** Bộ dữ liệu cô lập để chạy thử phần kho/bán hàng khi các phần của nhóm chưa tích hợp. */
@Component
@Profile("demo")
public class DemoDataInitializer implements DataInitializer {
    private final UserAccountManagement users;
    private final BeverageCatalog beverages;
    private final ComboCatalog combos;
    private final BeverageInventory inventory;
    private final String managerPassword;
    private final String staffPassword;

    public DemoDataInitializer(UserAccountManagement users, BeverageCatalog beverages, ComboCatalog combos,
                               BeverageInventory inventory, @Value("${demo.manager-password}") String managerPassword,
                               @Value("${demo.staff-password}") String staffPassword) {
        this.users = users;
        this.beverages = beverages;
        this.combos = combos;
        this.inventory = inventory;
        this.managerPassword = managerPassword;
        this.staffPassword = staffPassword;
    }

    @Override
    @Transactional
    public void initialize() {
        if (managerPassword.isBlank() || staffPassword.isBlank()) {
            throw new IllegalArgumentException("Profile demo cần DEMO_MANAGER_PASSWORD và DEMO_STAFF_PASSWORD");
        }
        if (users.findByUsername("manager").isEmpty()) {
            users.create("manager", UnencryptedPassword.of(managerPassword), Role.of("MANAGER"));
        }
        if (users.findByUsername("staff01").isEmpty()) {
            users.create("staff01", UnencryptedPassword.of(staffPassword), Role.of("STAFF"));
        }
        Beverage coke = beverage("DEMO-COCA330", "Coca-Cola 330 ml", 12000, 20);
        Beverage sprite = beverage("DEMO-SPRITE330", "Sprite 330 ml", 10000, 15);
        if (combos.findByCategory("demo-bootstrap").isEmpty()) {
            Combo combo = new Combo("Bộ giải khát", Money.of(32000, "VND"),
                    List.of(new ComboItem(coke, 2), new ComboItem(sprite, 1)));
            combo.addCategory("demo-bootstrap");
            combos.insert(combo, "DEMO-COMBO");
        }
    }

    private Beverage beverage(String code, String name, int price, int openingStock) {
        Beverage beverage = beverages.findByCode(code).orElseGet(() -> beverages.save(new Beverage(code, name,
                Money.of(price, "VND"), BeverageType.SOFT_DRINK, "Coca-Cola", 330, PackagingType.CAN)));
        if (inventory.findByProduct(beverage).isEmpty()) {
            inventory.save(new UniqueInventoryItem(beverage, Quantity.of(openingStock)));
        }
        return beverage;
    }
}
