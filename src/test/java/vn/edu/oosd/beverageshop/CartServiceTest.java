package vn.edu.oosd.beverageshop;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.util.List;
import org.javamoney.moneta.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.salespointframework.order.Cart;
import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.oosd.beverageshop.catalog.*;
import vn.edu.oosd.beverageshop.combo.*;
import vn.edu.oosd.beverageshop.order.CartService;
import vn.edu.oosd.beverageshop.shared.BusinessException;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@WithMockUser(username = "cart-staff", roles = "STAFF")
class CartServiceTest {
    @Autowired CartService service;
    @Autowired BeverageCatalog catalog;
    @Autowired ComboCatalog combos;
    @Autowired UserAccountManagement users;
    Beverage coke;
    Beverage sprite;
    Combo combo;

    @BeforeEach
    void setup() {
        users.create("cart-staff", UnencryptedPassword.of("test-password"), Role.of("STAFF"));
        coke = catalog.save(new Beverage("CART-COCA", "Coca-Cola", Money.of(12000, "VND"),
                BeverageType.SOFT_DRINK, "Coca-Cola", 330, PackagingType.CAN));
        sprite = catalog.save(new Beverage("CART-SPRITE", "Sprite", Money.of(10000, "VND"),
                BeverageType.SOFT_DRINK, "Coca-Cola", 330, PackagingType.CAN));
        combo = combos.save(new Combo("Bộ giải khát", Money.of(32000, "VND"),
                List.of(new ComboItem(coke, 2), new ComboItem(sprite, 1))));
    }

    @Test
    void leavesCartUnchangedWhenComboDemandOverflows() {
        Cart cart = new Cart();
        service.add(cart, coke.getId(), 1);
        assertThatExceptionOfType(ArithmeticException.class)
                .isThrownBy(() -> service.add(cart, combo.getId(), Integer.MAX_VALUE));
        assertThat(cart.size()).isEqualTo(1);
        assertThat(cart.getQuantity(coke).getAmount()).isEqualByComparingTo("1");
    }

    @Test
    void aggregatesRetailAndComboDemandAndCalculatesServerTotal() {
        Cart cart = new Cart();
        service.add(cart, combo.getId(), 1);
        service.add(cart, combo.getId(), 1);
        service.add(cart, coke.getId(), 1);
        var summary = service.summary(cart);
        assertThat(cart.size()).isEqualTo(2);
        assertThat(summary.total()).isEqualByComparingTo(BigDecimal.valueOf(76000));
        assertThat(summary.stockDemand().entries()).anySatisfy(entry -> {
            assertThat(entry.beverageId()).isEqualTo(coke.getId());
            assertThat(entry.units()).isEqualTo(5);
        }).anySatisfy(entry -> {
            assertThat(entry.beverageId()).isEqualTo(sprite.getId());
            assertThat(entry.units()).isEqualTo(2);
        });
    }

    @Test
    void updatesAbsoluteQuantityRemovesItemsAndKeepsCartsIndependent() {
        Cart first = new Cart();
        Cart second = new Cart();
        service.add(first, coke.getId(), 2);
        service.setQuantity(first, coke.getId(), 3);
        assertThat(first.getQuantity(coke).getAmount()).isEqualByComparingTo("3");
        assertThat(second.isEmpty()).isTrue();
        service.remove(first, coke.getId());
        assertThat(service.summary(first).total()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void rejectsInvalidQuantitiesAndInactiveComboComponents() {
        Cart cart = new Cart();
        assertThatIllegalArgumentException().isThrownBy(() -> service.add(cart, coke.getId(), 0));
        assertThatIllegalArgumentException().isThrownBy(() -> service.add(cart, coke.getId(), -1));
        coke.setActive(false);
        assertThatExceptionOfType(BusinessException.class).isThrownBy(() -> service.add(cart, combo.getId(), 1));
        assertThat(cart.isEmpty()).isTrue();
    }

    @Test
    void refreshesPricesFromCatalogAndDetectsComboCompositionChanges() {
        Cart cart = new Cart();
        service.add(cart, combo.getId(), 1);
        String previous = service.summary(cart).contentVersion();
        combo.replaceItems(List.of(new ComboItem(coke, 1), new ComboItem(sprite, 2)));
        assertThat(service.summary(cart).contentVersion()).isNotEqualTo(previous);
        combo.changePrice(Money.of(35000, "VND"));
        assertThat(service.summary(cart).total()).isEqualByComparingTo("35000");
    }
}
