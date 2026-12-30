package vn.edu.oosd.beverageshop;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.javamoney.moneta.Money;
import org.junit.jupiter.api.Test;
import org.salespointframework.order.Cart;
import org.salespointframework.useraccount.UserAccount.UserAccountIdentifier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.oosd.beverageshop.catalog.*;
import vn.edu.oosd.beverageshop.combo.*;
import vn.edu.oosd.beverageshop.order.BeverageOrder;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SalespointMappingTest {
    @Autowired BeverageCatalog beverages;
    @Autowired ComboCatalog combos;

    @Test
    void mapsProductInheritanceAndCalculatesMixedCartInVnd() {
        Beverage coke = beverages.save(new Beverage("COCA330", "Coca-Cola", Money.of(12000, "VND"),
                BeverageType.SOFT_DRINK, "Coca-Cola", 330, PackagingType.CAN));
        Beverage sprite = beverages.save(new Beverage("SPRITE330", "Sprite", Money.of(10000, "VND"),
                BeverageType.SOFT_DRINK, "Coca-Cola", 330, PackagingType.CAN));
        Combo combo = combos.save(new Combo("Bộ giải khát", Money.of(32000, "VND"),
                List.of(new ComboItem(coke, 2), new ComboItem(sprite, 1))));
        Cart cart = new Cart();
        cart.addOrUpdateItem(combo, 2);
        cart.addOrUpdateItem(coke, 1);
        BeverageOrder order = new BeverageOrder(UserAccountIdentifier.of("mapping-test"));
        cart.addItemsTo(order);

        assertThat(order.getTotal().isEqualTo(Money.of(76000, "VND"))).isTrue();
        assertThat(new BeverageOrder(UserAccountIdentifier.of("empty-test")).getTotal()
                .isEqualTo(Money.of(0, "VND"))).isTrue();
        assertThat(combos.findById(combo.getId())).isPresent();
    }
}
