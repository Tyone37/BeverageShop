package vn.edu.oosd.beverageshop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.salespointframework.core.DataInitializer;
import org.salespointframework.quantity.Quantity;
import org.salespointframework.useraccount.AuthenticationManagement;
import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.oosd.beverageshop.catalog.BeverageCatalog;
import vn.edu.oosd.beverageshop.combo.ComboCatalog;
import vn.edu.oosd.beverageshop.inventory.BeverageInventory;

@SpringBootTest(properties = {"demo.manager-password=test-manager-password", "demo.staff-password=test-staff-password"})
@ActiveProfiles({"demo", "test"})
class DemoDataInitializerTest {
    @Autowired @Qualifier("demoDataInitializer") DataInitializer initializer;
    @Autowired UserAccountManagement users;
    @Autowired AuthenticationManagement authentication;
    @Autowired BeverageCatalog beverages;
    @Autowired ComboCatalog combos;
    @Autowired BeverageInventory inventory;
    @Autowired TransactionTemplate transactions;

    @Test
    void createsUsableAccountsAndDoesNotResetStockOrDuplicateDataOnRestart() {
        var manager = users.findByUsername("manager").orElseThrow();
        assertThat(manager.hasRole(Role.of("MANAGER"))).isTrue();
        assertThat(authentication.matches(UnencryptedPassword.of("test-manager-password"), manager.getPassword())).isTrue();
        assertThat(users.findByUsername("staff01").orElseThrow().hasRole(Role.of("STAFF"))).isTrue();
        var coke = beverages.findByCode("DEMO-COCA330").orElseThrow();
        transactions.executeWithoutResult(status -> {
            var item = inventory.findByProduct(coke).orElseThrow();
            item.decreaseQuantity(Quantity.of(1));
            inventory.save(item);
        });
        initializer.initialize();
        assertThat(beverages.findAll()).hasSize(5);
        assertThat(beverages.findByCode("DEMO-COCA600")).isPresent();
        assertThat(beverages.findByCode("DEMO-TEA450")).isPresent();
        assertThat(beverages.findByCode("DEMO-COFFEE240")).isPresent();
        assertThat(combos.findAll()).hasSize(1);
        assertThat(inventory.findByProduct(coke).orElseThrow().getQuantity().getAmount()).isEqualByComparingTo("19");
    }
}
