package vn.edu.oosd.beverageshop;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.javamoney.moneta.Money;
import org.junit.jupiter.api.*;
import org.openqa.selenium.*;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.salespointframework.inventory.UniqueInventoryItem;
import org.salespointframework.order.Cart;
import org.salespointframework.quantity.Quantity;
import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.TestSecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.oosd.beverageshop.catalog.*;
import vn.edu.oosd.beverageshop.combo.*;
import vn.edu.oosd.beverageshop.inventory.BeverageInventory;
import vn.edu.oosd.beverageshop.order.*;
import vn.edu.oosd.beverageshop.shared.BusinessException;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrderQueryTest {
    @Autowired OrderQueryService queries;
    @Autowired CheckoutService checkout;
    @Autowired CartService carts;
    @Autowired UserAccountManagement users;
    @Autowired BeverageCatalog beverages;
    @Autowired ComboCatalog combos;
    @Autowired BeverageInventory inventory;
    @Autowired TransactionTemplate transactions;
    @Autowired MockMvc mvc;
    @MockitoSpyBean SaleLineSnapshotRepository snapshots;
    @LocalServerPort int port;
    String staff, other, manager, ownOrder, otherOrder;
    Beverage coke, sprite;
    Combo combo;

    @BeforeEach
    void setup() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        staff = "history-staff-" + suffix; other = "history-other-" + suffix; manager = "history-manager-" + suffix;
        for (String name : List.of(staff, other, manager)) users.create(name, UnencryptedPassword.of("test-password"),
                Role.of(name.equals(manager) ? "MANAGER" : "STAFF"));
        transactions.executeWithoutResult(status -> {
            coke = beverages.save(new Beverage("H-A-" + suffix, "Coca-Cola", Money.of(12000, "VND"), BeverageType.SOFT_DRINK, "Coca", 330, PackagingType.CAN));
            sprite = beverages.save(new Beverage("H-B-" + suffix, "Sprite", Money.of(10000, "VND"), BeverageType.SOFT_DRINK, "Coca", 330, PackagingType.CAN));
            combo = combos.save(new Combo("Bộ giải khát", Money.of(32000, "VND"), List.of(new ComboItem(coke, 2), new ComboItem(sprite, 1))));
            inventory.save(new UniqueInventoryItem(coke, Quantity.of(20)));
            inventory.save(new UniqueInventoryItem(sprite, Quantity.of(15)));
        });
        authenticate(staff, "STAFF");
        Cart cart = new Cart(); carts.add(cart, combo.getId(), 2); carts.add(cart, coke.getId(), 1);
        var quote = checkout.review(cart);
        ownOrder = checkout.confirm(cart, quote.requestKey(), quote.quoteVersion()).orderId();
        authenticate(other, "STAFF");
        Cart second = new Cart(); carts.add(second, coke.getId(), 1);
        var secondQuote = checkout.review(second);
        otherOrder = checkout.confirm(second, secondQuote.requestKey(), secondQuote.quoteVersion()).orderId();
        authenticate(staff, "STAFF");
        clearInvocations(snapshots);
    }

    @AfterEach void cleanup() { TestSecurityContextHolder.clearContext(); }

    @Test
    void staffSeesOnlyOwnOrdersAndCannotWidenScopeThroughSearch() throws Exception {
        assertThat(queries.visibleOrders("")).extracting(OrderQueryService.Summary::id).containsExactly(ownOrder);
        assertThat(queries.visibleOrders(other)).isEmpty();
        assertThat(queries.visibleOrders(otherOrder)).isEmpty();
        mvc.perform(get("/orders").param("sellerId", users.findByUsername(other).orElseThrow().getId().toString())
                        .param("role", "MANAGER"))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString(ownOrder)))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(otherOrder))));
        mvc.perform(get("/orders").param("q", otherOrder)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Không có đơn hàng phù hợp")));
    }

    @Test
    void managerSeesBothSellersAndCanSearchAndOpenTheirOrders() throws Exception {
        authenticate(manager, "MANAGER");
        assertThat(queries.visibleOrders("")).extracting(OrderQueryService.Summary::id).contains(ownOrder, otherOrder);
        assertThat(queries.visibleOrders("  " + staff.toUpperCase() + "  ")).extracting(OrderQueryService.Summary::id).containsExactly(ownOrder);
        assertThat(queries.visibleOrders(otherOrder)).extracting(OrderQueryService.Summary::id).containsExactly(otherOrder);
        assertThat(queries.detail(otherOrder).order().seller()).isEqualTo(other);
        mvc.perform(get("/orders/" + ownOrder)).andExpect(status().isOk()).andExpect(view().name("order/detail"));
        mvc.perform(get("/orders/" + otherOrder)).andExpect(status().isOk());
    }

    @Test
    void foreignAndMissingOrdersReturnSame404BeforeReadingSnapshots() throws Exception {
        assertThatThrownBy(() -> queries.detail(otherOrder)).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getCode()).isEqualTo("ORDER_NOT_FOUND"));
        verifyNoInteractions(snapshots);
        String foreign = mvc.perform(get("/orders/" + otherOrder)).andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get("/orders/not-found")).andExpect(status().isNotFound())
                .andExpect(model().attribute("message", "Không tìm thấy đơn hàng trong phạm vi bạn được xem."));
        assertThat(foreign).doesNotContain(otherOrder, other);
        verifyNoInteractions(snapshots);
    }

    @Test
    void detailUsesHistoricalNamePriceAndComboContentsAfterCatalogChanges() throws Exception {
        transactions.executeWithoutResult(status -> {
            var changed = combos.findById(combo.getId()).orElseThrow();
            changed.setName("Combo đã sửa"); changed.changePrice(Money.of(99000, "VND"));
            changed.replaceItems(List.of(new ComboItem(coke, 1), new ComboItem(sprite, 3))); combos.save(changed);
            var drink = beverages.findById(coke.getId()).orElseThrow();
            drink.setName("Tên mới"); drink.changePrice(Money.of(50000, "VND")); drink.setActive(false); beverages.save(drink);
        });
        var detail = queries.detail(ownOrder);
        assertThat(detail.order().total()).isEqualByComparingTo("76000");
        assertThat(detail.order().status()).isEqualTo("Hoàn tất");
        assertThat(detail.order().createdAt()).isNotNull();
        assertThat(detail.lines()).hasSize(2).anySatisfy(line -> {
            assertThat(line.name()).isEqualTo("Bộ giải khát");
            assertThat(line.unitPrice()).isEqualByComparingTo("32000");
            assertThat(line.quantity()).isEqualTo(2);
            assertThat(line.total()).isEqualByComparingTo("64000");
            assertThat(line.components()).anySatisfy(component -> {
                assertThat(component.name()).isEqualTo("Coca-Cola");
                assertThat(component.code()).isEqualTo(coke.getCode());
                assertThat(component.unitsPerCombo()).isEqualTo(2);
            });
        });
        mvc.perform(get("/orders/" + ownOrder)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("76.000")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Combo đã sửa"))));
    }

    @Test
    void lockedAccountCannotListOrReadEvenWithExistingAuthentication() throws Exception {
        var locked = users.findByUsername(staff).orElseThrow(); locked.setEnabled(false); users.save(locked);
        assertThatExceptionOfType(AccessDeniedException.class).isThrownBy(() -> queries.visibleOrders(""));
        assertThatExceptionOfType(AccessDeniedException.class).isThrownBy(() -> queries.detail(ownOrder));
        mvc.perform(get("/orders")).andExpect(status().isForbidden());
        mvc.perform(get("/orders/" + ownOrder)).andExpect(status().isForbidden());
        verifyNoInteractions(snapshots);
    }

    @Test
    void anonymousAndUnsupportedRolesCannotReadHistory() throws Exception {
        mvc.perform(get("/orders").with(anonymous())).andExpect(status().is3xxRedirection());
        mvc.perform(get("/orders/" + ownOrder).with(anonymous())).andExpect(status().is3xxRedirection());
        authenticate(staff, "OTHER");
        assertThatExceptionOfType(AccessDeniedException.class).isThrownBy(() -> queries.visibleOrders(""));
        mvc.perform(get("/orders")).andExpect(status().isForbidden());
    }

    @Test
    void invalidSearchAndMissingSnapshotsHaveExplicitErrors() throws Exception {
        mvc.perform(get("/orders").param("q", "x".repeat(101))).andExpect(status().isBadRequest());
        // Nếu dữ liệu lịch sử thiếu, không lấy giá hiện tại để dựng lại hóa đơn.
        doReturn(List.of()).when(snapshots).findByIdOrderId(ownOrder);
        mvc.perform(get("/orders/" + ownOrder)).andExpect(status().isConflict())
                .andExpect(model().attribute("message", "Đơn hàng thiếu dữ liệu lịch sử; vui lòng liên hệ quản lý."));
    }

    @Test
    void managerCanStillReadOrderAfterSellerIsLockedAndProfileChanges() {
        var seller = users.findByUsername(staff).orElseThrow();
        seller.setEnabled(false).setFirstname("Tên mới"); users.save(seller);
        authenticate(manager, "MANAGER");
        assertThat(queries.detail(ownOrder).order().seller()).isEqualTo(staff);
        assertThat(queries.visibleOrders(staff)).extracting(OrderQueryService.Summary::id).containsExactly(ownOrder);
    }

    @Test
    @Tag("selenium")
    void browserShowsHistoryAndDetailsAndRejectsForeignOrder() throws Exception {
        TestSecurityContextHolder.clearContext();
        var options = new ChromeOptions();
        options.addArguments("--headless=new", "--no-sandbox", "--disable-dev-shm-usage", "--window-size=1280,1000");
        WebDriver driver = new ChromeDriver(options);
        try {
            var wait = new WebDriverWait(driver, Duration.ofSeconds(10)); wait.ignoring(StaleElementReferenceException.class);
            String base = "http://localhost:" + port;
            driver.get(base + "/login");
            driver.findElement(By.id("username")).sendKeys(staff); driver.findElement(By.id("password")).sendKeys("test-password");
            driver.findElement(By.cssSelector("button[type=submit]")).click();
            wait.until(d -> !d.findElements(By.linkText("Tra cứu đơn hàng")).isEmpty());
            driver.findElement(By.linkText("Tra cứu đơn hàng")).click();
            wait.until(d -> d.findElement(By.tagName("body")).getText().contains(ownOrder));
            assertThat(driver.findElement(By.tagName("body")).getText()).doesNotContain(otherOrder);
            screenshot(driver, "history-desktop.png");
            driver.findElement(By.linkText(ownOrder)).click();
            wait.until(d -> d.findElement(By.tagName("h1")).getText().equals("Chi tiết đơn hàng"));
            assertThat(driver.findElement(By.tagName("body")).getText()).contains("76.000", "Coca-Cola", "Bộ giải khát", "2 đơn vị / combo");
            screenshot(driver, "detail-desktop.png");
            driver.manage().window().setSize(new Dimension(390, 844));
            screenshot(driver, "detail-mobile.png");
            assertThat(((Number) ((JavascriptExecutor) driver).executeScript("return document.documentElement.scrollWidth - window.innerWidth")).longValue()).isLessThanOrEqualTo(1);
            driver.get(base + "/orders/" + otherOrder);
            assertThat(driver.findElement(By.tagName("body")).getText()).contains("Không tìm thấy đơn hàng").doesNotContain(otherOrder, other);
        } finally { driver.quit(); }
    }

    private void authenticate(String name, String role) {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(name, "", List.of(new SimpleGrantedAuthority("ROLE_" + role))));
        TestSecurityContextHolder.setContext(context);
    }

    private void screenshot(WebDriver driver, String name) throws Exception {
        Path directory = Path.of("target", "order-screenshots"); Files.createDirectories(directory);
        Files.write(directory.resolve(name), ((TakesScreenshot) driver).getScreenshotAs(OutputType.BYTES));
    }
}
