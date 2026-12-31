package vn.edu.oosd.beverageshop;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.javamoney.moneta.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.salespointframework.inventory.UniqueInventoryItem;
import org.salespointframework.order.*;
import org.salespointframework.quantity.Quantity;
import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.oosd.beverageshop.catalog.*;
import vn.edu.oosd.beverageshop.combo.*;
import vn.edu.oosd.beverageshop.inventory.*;
import vn.edu.oosd.beverageshop.order.*;
import vn.edu.oosd.beverageshop.shared.BusinessException;

@SpringBootTest
@ActiveProfiles("test")
@WithMockUser(username = "checkout-staff", roles = "STAFF")
class CheckoutServiceTest {
    @Autowired CheckoutService checkout;
    @Autowired CartService carts;
    @Autowired BeverageCatalog beverages;
    @Autowired ComboCatalog combos;
    @Autowired BeverageInventory inventory;
    @Autowired UserAccountManagement users;
    @Autowired TransactionTemplate transactions;
    @Autowired CheckoutRequestRepository requests;
    @MockitoSpyBean OrderManagement<Order> orders;
    @MockitoSpyBean SaleLineSnapshotRepository snapshots;
    Beverage coke;
    Beverage sprite;
    Combo combo;

    @BeforeEach
    void setup() {
        for (String username : List.of("checkout-staff", "checkout-other")) {
            if (users.findByUsername(username).isEmpty()) {
                users.create(username, UnencryptedPassword.of("test-password"), Role.of("STAFF"));
            }
        }
        transactions.executeWithoutResult(status -> {
            String suffix = UUID.randomUUID().toString().substring(0, 8);
            coke = beverages.save(new Beverage("A-" + suffix, "Coca-Cola", Money.of(12000, "VND"),
                    BeverageType.SOFT_DRINK, "Coca-Cola", 330, PackagingType.CAN));
            sprite = beverages.save(new Beverage("B-" + suffix, "Sprite", Money.of(10000, "VND"),
                    BeverageType.SOFT_DRINK, "Coca-Cola", 330, PackagingType.CAN));
            combo = combos.save(new Combo("Bộ giải khát", Money.of(32000, "VND"),
                    List.of(new ComboItem(coke, 2), new ComboItem(sprite, 1))));
            inventory.save(new UniqueInventoryItem(coke, Quantity.of(20)));
            inventory.save(new UniqueInventoryItem(sprite, Quantity.of(15)));
        });
    }

    @Test
    void completesMixedSaleAndDeductsComponentsExactlyOnce() {
        Cart cart = mixedCart();
        SaleQuote quote = checkout.review(cart);
        var result = checkout.confirm(cart, quote.requestKey(), quote.quoteVersion());
        assertThat(result.status()).isEqualTo("COMPLETED");
        assertThat(result.total()).isEqualByComparingTo("76000");
        assertThat(stock(coke)).isEqualTo(15);
        assertThat(stock(sprite)).isEqualTo(13);
        assertThat(snapshots.findByIdOrderId(result.orderId())).hasSize(2);
        assertThat(cart.isEmpty()).isFalse(); // Controller mới được xóa giỏ sau khi service commit.
    }

    @Test
    void refusesCombinedDemandWhenRetailAndComboWouldOversell() {
        setStock(coke, 4);
        Cart cart = mixedCart();
        SaleQuote quote = checkout.review(cart);
        long previous = orderCount();
        assertBusiness("INSUFFICIENT_STOCK", () -> checkout.confirm(cart, quote.requestKey(), quote.quoteVersion()));
        assertThat(stock(coke)).isEqualTo(4);
        assertThat(stock(sprite)).isEqualTo(15);
        assertThat(orderCount()).isEqualTo(previous);
        assertThat(cart.size()).isEqualTo(2);
    }

    @Test
    void requiresConfirmationAgainAfterPriceChanges() {
        Cart cart = mixedCart();
        SaleQuote old = checkout.review(cart);
        transactions.executeWithoutResult(status -> {
            var item = combos.findById(combo.getId()).orElseThrow();
            item.changePrice(Money.of(35000, "VND"));
            combos.save(item);
        });
        assertBusiness("QUOTE_CHANGED", () -> checkout.confirm(cart, old.requestKey(), old.quoteVersion()));
        assertThat(stock(coke)).isEqualTo(20);
        SaleQuote updated = checkout.review(cart);
        assertThat(updated.total()).isEqualByComparingTo("82000");
        assertThat(checkout.confirm(cart, updated.requestKey(), updated.quoteVersion()).total()).isEqualByComparingTo("82000");
    }

    @Test
    void detectsChangedCartAndComboCompositionWithoutDeductingStock() {
        Cart cart = mixedCart();
        SaleQuote old = checkout.review(cart);
        transactions.executeWithoutResult(status -> {
            var updated = combos.findById(combo.getId()).orElseThrow();
            updated.replaceItems(List.of(new ComboItem(coke, 1), new ComboItem(sprite, 2)));
            combos.save(updated);
        });
        assertBusiness("QUOTE_CHANGED", () -> checkout.confirm(cart, old.requestKey(), old.quoteVersion()));
        SaleQuote refreshed = checkout.review(cart);
        carts.add(cart, coke.getId(), 1);
        assertBusiness("QUOTE_CHANGED", () -> checkout.confirm(cart, refreshed.requestKey(), refreshed.quoteVersion()));
        assertThat(stock(coke)).isEqualTo(20);
    }

    @Test
    void rejectsBeverageDeactivatedAfterReview() {
        Cart cart = mixedCart();
        SaleQuote quote = checkout.review(cart);
        transactions.executeWithoutResult(status -> {
            var updated = beverages.findById(coke.getId()).orElseThrow();
            updated.setActive(false);
            beverages.save(updated);
        });
        assertBusiness("PRODUCT_INACTIVE", () -> checkout.confirm(cart, quote.requestKey(), quote.quoteVersion()));
        assertThat(stock(coke)).isEqualTo(20);
        assertThat(cart.size()).isEqualTo(2);
    }

    @Test
    void rollsBackOrderAndSnapshotsWhenPaymentFails() {
        Cart cart = mixedCart();
        SaleQuote quote = checkout.review(cart);
        long previousOrders = orderCount();
        long previousSnapshots = snapshots.count();
        doReturn(false).when(orders).payOrder(any());
        assertBusiness("PAYMENT_FAILED", () -> checkout.confirm(cart, quote.requestKey(), quote.quoteVersion()));
        assertRolledBack(cart, quote, previousOrders, previousSnapshots);
    }

    @Test
    void rollsBackDeductionWhenCompletingOrderFails() {
        Cart cart = mixedCart();
        SaleQuote quote = checkout.review(cart);
        long previousOrders = orderCount();
        long previousSnapshots = snapshots.count();
        doThrow(new IllegalStateException("Lỗi hoàn tất giả lập")).when(orders).completeOrder(any());
        assertThatIllegalStateException().isThrownBy(() -> checkout.confirm(cart, quote.requestKey(), quote.quoteVersion()));
        assertRolledBack(cart, quote, previousOrders, previousSnapshots);
    }

    @Test
    void rollsBackWhenSnapshotPersistenceFails() {
        Cart cart = mixedCart();
        SaleQuote quote = checkout.review(cart);
        long previousOrders = orderCount();
        long previousSnapshots = snapshots.count();
        doThrow(new IllegalStateException("Lỗi snapshot giả lập")).when(snapshots).saveAllAndFlush(any());
        assertThatIllegalStateException().isThrownBy(() -> checkout.confirm(cart, quote.requestKey(), quote.quoteVersion()));
        assertRolledBack(cart, quote, previousOrders, previousSnapshots);
    }

    @Test
    void preservesHistoricalPriceNameAndComponentsAfterCatalogChanges() {
        Cart cart = mixedCart();
        SaleQuote quote = checkout.review(cart);
        var completed = checkout.confirm(cart, quote.requestKey(), quote.quoteVersion());
        transactions.executeWithoutResult(status -> {
            var updated = combos.findById(combo.getId()).orElseThrow();
            updated.changePrice(Money.of(35000, "VND"));
            updated.setName("Combo mới");
            updated.replaceItems(List.of(new ComboItem(coke, 1), new ComboItem(sprite, 2)));
            combos.save(updated);
            var drink = beverages.findById(coke.getId()).orElseThrow();
            drink.setName("Tên đồ uống mới");
            beverages.save(drink);
        });
        var snapshot = snapshots.findByIdOrderId(completed.orderId()).stream()
                .filter(it -> it.getId().getItemId().equals(combo.getId().toString())).findFirst().orElseThrow();
        assertThat(snapshot.getProductName()).isEqualTo("Bộ giải khát");
        assertThat(snapshot.getUnitPrice()).isEqualByComparingTo("32000");
        assertThat(snapshot.getComponents()).anySatisfy(component -> {
            assertThat(component.getBeverageCode()).isEqualTo(coke.getCode());
            assertThat(component.getBeverageName()).isEqualTo("Coca-Cola");
            assertThat(component.getUnitsPerCombo()).isEqualTo(2);
        });
        transactions.executeWithoutResult(status -> assertThat(orders.get(Order.OrderIdentifier.of(completed.orderId()))
                .orElseThrow().getTotal().isEqualTo(Money.of(76000, "VND"))).isTrue());
    }

    @Test
    void replaysSameRequestEvenAfterCartWasCleared() {
        Cart cart = mixedCart();
        SaleQuote quote = checkout.review(cart);
        var first = checkout.confirm(cart, quote.requestKey(), quote.quoteVersion());
        cart.clear();
        var retry = checkout.confirm(cart, quote.requestKey(), quote.quoteVersion());
        assertThat(retry.orderId()).isEqualTo(first.orderId());
        assertThat(retry.replayed()).isTrue();
        assertThat(stock(coke)).isEqualTo(15);
    }

    @Test
    void refusesEmptyCartWrongVersionAndAnotherSeller() {
        assertBusiness("EMPTY_CART", () -> checkout.review(new Cart()));
        Cart cart = mixedCart();
        SaleQuote quote = checkout.review(cart);
        assertBusiness("INVALID_CHECKOUT", () -> checkout.confirm(cart, quote.requestKey(), UUID.randomUUID()));
        var previous = SecurityContextHolder.getContext();
        try {
            authenticate("checkout-other");
            assertThatExceptionOfType(AccessDeniedException.class)
                    .isThrownBy(() -> checkout.confirm(cart, quote.requestKey(), quote.quoteVersion()));
        } finally { SecurityContextHolder.setContext(previous); }
    }

    @Test
    void concurrentSalesCannotSellTheLastBeverageTwice() throws Exception {
        setStock(coke, 1);
        Cart first = singleCart();
        Cart second = singleCart();
        SaleQuote one = checkout.review(first);
        SaleQuote two = checkout.review(second);
        var results = concurrently(() -> checkout.confirm(first, one.requestKey(), one.quoteVersion()),
                () -> checkout.confirm(second, two.requestKey(), two.quoteVersion()));
        assertThat(results.stream().filter(CheckoutService.CheckoutResult.class::isInstance)).hasSize(1);
        assertThat(results.stream().filter(BusinessException.class::isInstance).map(BusinessException.class::cast))
                .singleElement().satisfies(failure -> assertThat(failure.getCode()).isEqualTo("INSUFFICIENT_STOCK"));
        assertThat(stock(coke)).isZero();
    }

    @Test
    void concurrentDuplicateRequestsCreateOnlyOneOrder() throws Exception {
        Cart first = singleCart();
        Cart second = singleCart();
        SaleQuote quote = checkout.review(first);
        long previous = orderCount();
        var results = concurrently(() -> checkout.confirm(first, quote.requestKey(), quote.quoteVersion()),
                () -> checkout.confirm(second, quote.requestKey(), quote.quoteVersion()));
        var completed = results.stream().map(CheckoutService.CheckoutResult.class::cast).toList();
        assertThat(completed).extracting(CheckoutService.CheckoutResult::orderId).containsOnly(completed.getFirst().orderId());
        assertThat(completed).extracting(CheckoutService.CheckoutResult::replayed).containsExactlyInAnyOrder(false, true);
        assertThat(orderCount()).isEqualTo(previous + 1);
        assertThat(stock(coke)).isEqualTo(19);
    }

    private Cart mixedCart() {
        Cart cart = new Cart();
        carts.add(cart, combo.getId(), 2);
        carts.add(cart, coke.getId(), 1);
        return cart;
    }

    private Cart singleCart() {
        Cart cart = new Cart();
        carts.add(cart, coke.getId(), 1);
        return cart;
    }

    private int stock(Beverage beverage) {
        return inventory.findByProductIdentifier(beverage.getId()).orElseThrow().getQuantity().getAmount().intValueExact();
    }

    private void setStock(Beverage beverage, int quantity) {
        transactions.executeWithoutResult(status -> {
            var item = inventory.findByProductIdentifier(beverage.getId()).orElseThrow();
            item.decreaseQuantity(Quantity.of(item.getQuantity().getAmount().intValueExact() - quantity));
            inventory.save(item);
        });
    }

    private long orderCount() { return orders.findAll(Pageable.unpaged()).getTotalElements(); }

    private void assertRolledBack(Cart cart, SaleQuote quote, long previousOrders, long previousSnapshots) {
        assertThat(stock(coke)).isEqualTo(20);
        assertThat(stock(sprite)).isEqualTo(15);
        assertThat(orderCount()).isEqualTo(previousOrders);
        assertThat(snapshots.count()).isEqualTo(previousSnapshots);
        assertThat(requests.findById(quote.requestKey()).orElseThrow().getOrder()).isNull();
        assertThat(cart.size()).isEqualTo(2);
    }

    private void assertBusiness(String code, org.assertj.core.api.ThrowableAssert.ThrowingCallable operation) {
        assertThatExceptionOfType(BusinessException.class).isThrownBy(operation)
                .satisfies(failure -> assertThat(failure.getCode()).isEqualTo(code));
    }

    private List<Object> concurrently(Callable<?> first, Callable<?> second) throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<Object> one = executor.submit(asActor(first, barrier));
            Future<Object> two = executor.submit(asActor(second, barrier));
            return List.of(one.get(20, TimeUnit.SECONDS), two.get(20, TimeUnit.SECONDS));
        }
    }

    private Callable<Object> asActor(Callable<?> operation, CyclicBarrier barrier) {
        return () -> {
            authenticate("checkout-staff");
            try {
                barrier.await(5, TimeUnit.SECONDS);
                return operation.call();
            } catch (BusinessException failure) {
                return failure;
            } finally { SecurityContextHolder.clearContext(); }
        };
    }

    private void authenticate(String username) {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(username, "", List.of(new SimpleGrantedAuthority("ROLE_STAFF"))));
        SecurityContextHolder.setContext(context);
    }
}
