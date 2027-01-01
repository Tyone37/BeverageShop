package vn.edu.oosd.beverageshop;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.javamoney.moneta.Money;
import org.junit.jupiter.api.*;
import org.openqa.selenium.*;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.salespointframework.inventory.UniqueInventoryItem;
import org.salespointframework.order.Order;
import org.salespointframework.order.OrderManagement;
import org.salespointframework.quantity.Quantity;
import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.oosd.beverageshop.catalog.*;
import vn.edu.oosd.beverageshop.combo.*;
import vn.edu.oosd.beverageshop.inventory.BeverageInventory;
import vn.edu.oosd.beverageshop.order.OrderTestFixtures;
import vn.edu.oosd.beverageshop.order.SaleLineSnapshotRepository;

/** Runs the new views against real API endpoints, security, transactions and a separate H2 database. */
@Tag("selenium")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class BusinessUiBrowserTest {
    @LocalServerPort int port;
    @Autowired UserAccountManagement users;
    @Autowired BeverageCatalog beverages;
    @Autowired ComboCatalog combos;
    @Autowired BeverageInventory inventory;
    @Autowired OrderManagement<Order> orders;
    @Autowired TransactionTemplate transactions;
    @Autowired SaleLineSnapshotRepository snapshots;
    WebDriver driver;
    WebDriverWait wait;
    String suffix, manager, staff;
    Beverage coke, sprite;
    Combo combo;

    @BeforeEach void setup() {
        suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
        manager = "ui-manager-" + suffix; staff = "ui-staff-" + suffix;
        users.create(manager, UnencryptedPassword.of("ui-password"), Role.of("MANAGER"));
        users.create(staff, UnencryptedPassword.of("ui-password"), Role.of("STAFF"));
        transactions.executeWithoutResult(status -> {
            coke = beverages.save(new Beverage("UI-C-" + suffix, "Coca UI " + suffix, Money.of(12000, "VND"), BeverageType.SOFT_DRINK, "Coca", 330, PackagingType.CAN));
            sprite = beverages.save(new Beverage("UI-S-" + suffix, "Sprite UI " + suffix, Money.of(10000, "VND"), BeverageType.SOFT_DRINK, "Sprite", 330, PackagingType.CAN));
            combo = combos.insert(new Combo("Combo UI " + suffix, Money.of(32000, "VND"), List.of(new ComboItem(coke, 2), new ComboItem(sprite, 1))), "UI-CB-" + suffix);
            inventory.save(new UniqueInventoryItem(coke, Quantity.of(20)));
            inventory.save(new UniqueInventoryItem(sprite, Quantity.of(15)));
        });
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--headless=new", "--no-sandbox", "--disable-dev-shm-usage", "--window-size=1440,1100");
        driver = new ChromeDriver(options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(15));
        wait.ignoring(StaleElementReferenceException.class);
    }

    @AfterEach void closeBrowser(TestInfo info) throws Exception {
        if (driver != null) {
            try { screenshot("last-" + info.getTestMethod().orElseThrow().getName() + ".png"); }
            finally { driver.quit(); }
        }
    }

    @Test void managerCreatesCatalogComboAndReceiptsStaffSellsAndOpensHistoricalOrder() throws Exception {
        login(manager);
        String cokeCode = "FORM-C-" + suffix, spriteCode = "FORM-S-" + suffix;
        createDrink(cokeCode, "Coca-Cola 330 ml " + suffix, "12000");
        createDrink(spriteCode, "Sprite 330 ml " + suffix, "10000");
        Beverage createdCoke = beverages.findByCode(cokeCode).orElseThrow();
        Beverage createdSprite = beverages.findByCode(spriteCode).orElseThrow();
        assertThat(stock(createdCoke)).isZero();

        go("/combos/new"); visible("combo-form");
        fill("code", "FORM-CB-" + suffix); fill("name", "Bộ giải khát " + suffix); fill("price", "32000");
        selectComponent(0, createdCoke.getId().toString(), "2");
        driver.findElement(By.id("add-component")).click(); selectComponent(1, createdSprite.getId().toString(), "1");
        driver.findElement(By.id("save-combo")).click(); wait.until(d -> d.getCurrentUrl().endsWith("/combos"));
        wait.until(d -> d.findElement(By.id("combo-rows")).getText().contains("FORM-CB-" + suffix));
        String comboId = combos.matches("FORM-CB-" + suffix).getFirst().combo().getId().toString();
        screenshot("combos-desktop.png");

        receiveThroughUi(createdCoke, 20); receiveThroughUi(createdSprite, 15);
        assertThat(driver.findElement(By.id("receipt-rows")).getText()).contains(manager, "15");
        screenshot("inventory-desktop.png");
        logout(); login(staff);
        add(comboId, "FORM-CB-" + suffix, 2); add(createdCoke.getId().toString(), cokeCode, 1);
        fill("cart-quantity-" + createdCoke.getId(), "2");
        driver.findElement(By.cssSelector("[data-cart-id='" + createdCoke.getId() + "'] button[type=submit]")).click(); cartTotal("88.000,00 VND");
        fill("cart-quantity-" + createdCoke.getId(), "1");
        driver.findElement(By.cssSelector("[data-cart-id='" + createdCoke.getId() + "'] button[type=submit]")).click(); cartTotal("76.000,00 VND");
        driver.findElement(By.cssSelector("[data-remove-id='" + createdCoke.getId() + "']")).click(); cartTotal("64.000,00 VND");
        add(createdCoke.getId().toString(), cokeCode, 1);
        cartTotal("76.000,00 VND"); screenshot("sales-desktop.png");
        driver.findElement(By.id("review-sale")).click(); visible("checkout-dialog");
        assertThat(driver.findElement(By.id("quote-total")).getText()).isEqualTo("76.000,00 VND");
        screenshot("checkout-desktop.png");
        driver.findElement(By.id("confirm-sale")).click(); visible("sale-result");
        assertThat(stock(createdCoke)).isEqualTo(15); assertThat(stock(createdSprite)).isEqualTo(13);
        assertThat(driver.findElements(By.cssSelector("[data-cart-id]"))).isEmpty();
        String orderUrl = driver.findElement(By.id("sale-order-link")).getAttribute("href");
        driver.findElement(By.id("sale-order-link")).click();
        wait.until(d -> d.findElement(By.tagName("h1")).getText().equals("Chi tiết đơn hàng"));
        assertThat(driver.findElement(By.tagName("body")).getText()).contains("76.000,00", "32.000,00", "2 đơn vị / combo");

        go("/beverages?q=" + cokeCode); visible("beverage-rows");
        wait.until(d -> d.findElement(By.id("beverage-rows")).getText().contains(cokeCode));
        assertThat(driver.findElements(By.linkText("Thêm đồ uống"))).isEmpty();
        driver.findElement(By.cssSelector("[data-details='" + createdCoke.getId() + "']")).click(); visible("details-dialog");
        assertThat(driver.findElement(By.id("details-content")).getText()).contains("330 ml", "Lon", "12.000,00");
        driver.findElement(By.id("details-close")).click();
        logout(); login(manager);
        go("/beverages/" + createdCoke.getId() + "/edit"); visible("beverage-form");
        fill("price", "15000"); fill("name", "Tên mới sau khi bán"); driver.findElement(By.id("save-beverage")).click();
        wait.until(d -> d.getCurrentUrl().endsWith("/beverages"));
        wait.until(d -> !d.findElements(By.cssSelector("[data-status='" + createdCoke.getId() + "']")).isEmpty());
        driver.findElement(By.cssSelector("[data-status='" + createdCoke.getId() + "']")).click(); visible("status-dialog");
        driver.findElement(By.id("status-confirm")).click(); wait.until(d -> !d.findElement(By.id("status-dialog")).isDisplayed());
        wait.until(d -> d.findElement(By.cssSelector("tr[data-item-id='" + createdCoke.getId() + "']")).getText().contains("Ngừng kinh doanh"));
        driver.findElement(By.cssSelector("[data-status='" + createdCoke.getId() + "']")).click(); visible("status-dialog");
        driver.findElement(By.id("status-confirm")).click(); wait.until(d -> !d.findElement(By.id("status-dialog")).isDisplayed());

        go("/combos/" + comboId + "/edit"); visible("combo-form");
        assertThat(driver.findElement(By.id("price")).getAttribute("value")).isEqualTo("32.000");
        selectComponent(0, createdCoke.getId().toString(), "1"); selectComponent(1, createdSprite.getId().toString(), "2");
        driver.findElement(By.id("save-combo")).click(); wait.until(d -> d.getCurrentUrl().endsWith("/combos"));
        go("/combos/" + comboId + "/edit"); visible("combo-form"); fill("price", "35000");
        driver.findElement(By.id("save-combo")).click(); wait.until(d -> d.getCurrentUrl().endsWith("/combos"));
        driver.get(orderUrl); wait.until(d -> d.findElement(By.tagName("body")).getText().contains("76.000,00"));
        assertThat(driver.findElement(By.tagName("body")).getText()).doesNotContain("Tên mới sau khi bán");
        assertThat(stock(createdCoke)).isEqualTo(15);
        ((ChromeDriver) driver).executeCdpCommand("Emulation.setDeviceMetricsOverride", Map.of("width", 390, "height", 844, "deviceScaleFactor", 1, "mobile", true));
        go("/sales"); visible("cart-lines"); screenshot("sales-mobile.png"); assertNoPageOverflow();
        go("/inventory"); visible("stock-rows"); assertNoPageOverflow();
    }

    @Test void changedPriceShowsNewQuoteAndRequiresAnotherExplicitConfirmation() {
        login(staff); add(coke.getId().toString(), coke.getCode(), 1); cartTotal("12.000,00 VND");
        driver.findElement(By.id("review-sale")).click(); visible("checkout-dialog");
        long before = orderCount();
        transactions.executeWithoutResult(status -> { var changed = beverages.findById(coke.getId()).orElseThrow(); changed.changePrice(Money.of(15000, "VND")); beverages.save(changed); });
        driver.findElement(By.id("confirm-sale")).click();
        wait.until(d -> d.findElement(By.id("quote-total")).getText().equals("15.000,00 VND"));
        assertThat(orderCount()).isEqualTo(before); assertThat(stock(coke)).isEqualTo(20);
        assertThat(driver.findElement(By.id("checkout-notice")).getText()).contains("xác nhận");
        driver.findElement(By.id("confirm-sale")).click(); visible("sale-result");
        assertThat(driver.findElement(By.id("sale-result-total")).getText()).isEqualTo("15.000,00 VND");
        assertThat(orderCount()).isEqualTo(before + 1);
    }

    @Test void cancelsReviewedComboWithoutStockOrRevenueAndShowsReasonInHistory() throws Exception {
        login(staff); add(combo.getId().toString(), "UI-CB-" + suffix, 2); cartTotal("64.000,00 VND");
        long before = orderCount();
        driver.findElement(By.id("review-sale")).click(); visible("checkout-dialog");
        driver.findElement(By.id("cancel-sale")).click(); visible("cancel-sale-form");
        driver.findElement(By.id("confirm-sale")).click();
        assertThat(orderCount()).isEqualTo(before); // Lý do bắt buộc, chưa gửi yêu cầu.
        fill("cancel-reason", "Khách đổi ý mua combo");
        assertThat(((JavascriptExecutor) driver).executeScript("return document.querySelector('#cancel-reason').validationMessage")).isEqualTo("");
        screenshot("cancel-review.png");
        driver.findElement(By.id("confirm-sale")).click(); visible("sale-result");
        assertThat(driver.findElement(By.id("sale-result-title")).getText()).isEqualTo("Đơn hàng đã hủy");
        assertThat(driver.findElement(By.id("sale-result-message")).getText()).contains("không ghi nhận doanh thu");
        assertThat(orderCount()).isEqualTo(before + 1); assertThat(stock(coke)).isEqualTo(20); assertThat(stock(sprite)).isEqualTo(15);
        String orderUrl = driver.findElement(By.id("sale-order-link")).getAttribute("href");
        driver.findElement(By.id("sale-order-link")).click();
        wait.until(d -> d.findElement(By.tagName("body")).getText().contains("Khách đổi ý mua combo"));
        assertThat(driver.findElement(By.tagName("body")).getText()).contains("Đã hủy", staff, "64.000,00", "2 đơn vị / combo");
        assertThat(driver.findElements(By.id("order-cancel-form"))).isEmpty(); screenshot("canceled-order-history.png");
        logout(); login(manager); go("/statistics");
        String orderId = orderUrl.substring(orderUrl.lastIndexOf('/') + 1);
        assertThat(driver.findElement(By.tagName("body")).getText()).doesNotContain(orderId);
    }

    @Test void cancellationKeepsIntentAfterRequoteAndLostReplyReload() {
        login(staff); add(coke.getId().toString(), coke.getCode(), 1); cartTotal("12.000,00 VND");
        driver.findElement(By.id("review-sale")).click(); visible("checkout-dialog");
        driver.findElement(By.id("cancel-sale")).click(); fill("cancel-reason", "Khách không lấy hàng");
        transactions.executeWithoutResult(status -> { var changed = beverages.findById(coke.getId()).orElseThrow(); changed.changePrice(Money.of(15000, "VND")); beverages.save(changed); });
        long before = orderCount();
        driver.findElement(By.id("confirm-sale")).click();
        wait.until(d -> d.findElement(By.id("quote-total")).getText().equals("15.000,00 VND"));
        wait.until(d -> d.findElement(By.id("confirm-sale")).isEnabled());
        assertThat(driver.findElement(By.id("confirm-sale")).getText()).isEqualTo("Xác nhận hủy đơn");
        assertThat(orderCount()).isEqualTo(before);
        ((JavascriptExecutor) driver).executeScript("""
                const original = window.fetch; let loseOnce = true;
                window.fetch = async (...args) => {
                    const response = await original(...args);
                    if (String(args[0]) === '/api/checkout/cancel' && loseOnce) {
                        loseOnce = false; throw new TypeError('Simulated lost cancellation reply');
                    }
                    return response;
                };
                """);
        driver.findElement(By.id("confirm-sale")).click();
        wait.until(d -> d.findElement(By.id("checkout-notice")).getText().contains("Chưa xác minh được kết quả"));
        assertThat(driver.findElement(By.id("cancel-sale")).isEnabled()).isFalse();
        assertThat(driver.findElement(By.id("close-review")).isEnabled()).isFalse();
        driver.navigate().refresh(); visible("checkout-dialog");
        wait.until(d -> d.findElement(By.id("confirm-sale")).isEnabled());
        assertThat(driver.findElement(By.id("confirm-sale")).getText()).isEqualTo("Kiểm tra lại lệnh hủy");
        assertThat(driver.findElement(By.id("cancel-reason")).getAttribute("value")).isEqualTo("Khách không lấy hàng");
        driver.findElement(By.id("confirm-sale")).click(); visible("sale-result");
        assertThat(driver.findElement(By.id("sale-result-title")).getText()).isEqualTo("Đơn hàng đã hủy");
        assertThat(driver.findElement(By.id("sale-result-total")).getText()).isEqualTo("15.000,00 VND");
        assertThat(orderCount()).isEqualTo(before + 1); assertThat(stock(coke)).isEqualTo(20);
    }

    @Test void ownerCancelsPersistedOpenFromOrderDetails() {
        String orderId = transactions.execute(status -> OrderTestFixtures.open(orders, snapshots,
                users.findByUsername(staff).orElseThrow(), coke));
        login(staff); go("/orders/" + orderId); visible("order-cancel-form");
        fill("order-cancel-reason", "Hủy đơn OPEN đã lưu");
        driver.findElement(By.id("order-cancel-ack")).click();
        driver.findElement(By.id("order-cancel-submit")).click();
        wait.until(d -> d.findElement(By.tagName("body")).getText().contains("Đã hủy"));
        assertThat(driver.findElement(By.tagName("body")).getText()).contains("Hủy đơn OPEN đã lưu", staff);
        assertThat(driver.findElements(By.id("order-cancel-form"))).isEmpty();
        assertThat(stock(coke)).isEqualTo(20);
    }

    @Test void changedComboContentsRequireConfirmationEvenWhenPriceStaysTheSame() {
        login(staff); add(combo.getId().toString(), "UI-CB-" + suffix, 1); cartTotal("32.000,00 VND");
        driver.findElement(By.id("review-sale")).click(); visible("checkout-dialog"); long before = orderCount();
        transactions.executeWithoutResult(status -> { var changed = combos.findById(combo.getId()).orElseThrow(); changed.replaceItems(List.of(new ComboItem(coke, 1), new ComboItem(sprite, 2))); combos.save(changed); });
        driver.findElement(By.id("confirm-sale")).click();
        wait.until(d -> d.findElement(By.id("checkout-notice")).isDisplayed());
        assertThat(orderCount()).isEqualTo(before);
        assertThat(driver.findElement(By.id("quote-lines")).getText()).contains("2 × " + sprite.getName());
        driver.findElement(By.id("confirm-sale")).click(); visible("sale-result");
        assertThat(stock(coke)).isEqualTo(19); assertThat(stock(sprite)).isEqualTo(13);
    }

    @Test void insufficientStockPreservesCartAndSaleCanBeRetriedAfterRestocking() {
        setStock(coke, 1); login(staff); add(coke.getId().toString(), coke.getCode(), 2); cartTotal("24.000,00 VND");
        long before = orderCount(); driver.findElement(By.id("review-sale")).click(); visible("checkout-dialog");
        driver.findElement(By.id("confirm-sale")).click();
        wait.until(d -> d.findElement(By.id("checkout-notice")).getText().contains("Không đủ tồn kho"));
        assertThat(orderCount()).isEqualTo(before); assertThat(stock(coke)).isEqualTo(1);
        driver.findElement(By.id("close-review")).click(); cartTotal("24.000,00 VND");
        assertThat(driver.findElement(By.id("cart-quantity-" + coke.getId())).getAttribute("value")).isEqualTo("2");
        setStock(coke, 2); driver.findElement(By.id("review-sale")).click(); visible("checkout-dialog");
        driver.findElement(By.id("confirm-sale")).click(); visible("sale-result"); assertThat(stock(coke)).isZero();
    }

    @Test void inactiveComboCanBeRemovedAfterReloadWithoutDiscardingOtherCartLines() {
        login(staff); add(combo.getId().toString(), "UI-CB-" + suffix, 1); add(sprite.getId().toString(), sprite.getCode(), 1); cartTotal("42.000,00 VND");
        transactions.executeWithoutResult(status -> { var changed = beverages.findById(coke.getId()).orElseThrow(); changed.setActive(false); beverages.save(changed); });
        driver.navigate().refresh(); visible("repair-cart");
        assertThat(driver.findElement(By.id("review-sale")).isEnabled()).isFalse();
        driver.findElement(By.id("repair-cart")).click(); cartTotal("10.000,00 VND");
        assertThat(driver.findElements(By.cssSelector("[data-cart-id]"))).hasSize(1);
        assertThat(driver.findElement(By.id("cart-lines")).getText()).contains(sprite.getName()).doesNotContain(combo.getName());
        assertThat(stock(coke)).isEqualTo(20); assertThat(stock(sprite)).isEqualTo(15);
    }

    @Test void lostConfirmationReplyIsRecoveredAfterReloadWithoutSellingTwice() {
        login(staff); add(coke.getId().toString(), coke.getCode(), 1); cartTotal("12.000,00 VND");
        driver.findElement(By.id("review-sale")).click(); visible("checkout-dialog"); long before = orderCount();
        ((JavascriptExecutor) driver).executeScript("""
                const original = window.fetch; let loseOnce = true;
                window.fetch = async (...args) => {
                    const response = await original(...args);
                    if (String(args[0]) === '/api/checkout/confirm' && loseOnce) {
                        loseOnce = false; throw new TypeError('Simulated lost confirmation reply');
                    }
                    return response;
                };
                """);
        driver.findElement(By.id("confirm-sale")).click();
        wait.until(d -> d.findElement(By.id("checkout-notice")).getText().contains("Chưa xác minh được kết quả"));
        assertThat(orderCount()).isEqualTo(before + 1); assertThat(stock(coke)).isEqualTo(19);
        assertThat(driver.findElement(By.id("close-review")).isEnabled()).isFalse();
        driver.navigate().refresh(); visible("checkout-dialog");
        wait.until(d -> d.findElement(By.id("confirm-sale")).isEnabled());
        driver.findElement(By.id("confirm-sale")).click(); visible("sale-result");
        assertThat(driver.findElement(By.id("sale-result-message")).getText()).contains("trước đó");
        assertThat(orderCount()).isEqualTo(before + 1); assertThat(stock(coke)).isEqualTo(19);
        assertThat(driver.findElements(By.cssSelector("[data-cart-id]"))).isEmpty();
    }

    @Test void serverValidationKeepsFormValuesAndDecimalPricesRoundTripWithoutRounding() {
        login(manager); go("/beverages/new"); visible("beverage-form");
        fillDrink(coke.getCode(), "Không được mất tên đã nhập", "12000");
        driver.findElement(By.id("save-beverage")).click();
        wait.until(d -> d.findElement(By.id("page-notice")).getText().contains("đã tồn tại"));
        assertThat(driver.findElement(By.id("name")).getAttribute("value")).isEqualTo("Không được mất tên đã nhập");
        go("/beverages/" + coke.getId() + "/edit"); visible("beverage-form");
        assertThat(driver.findElement(By.id("price")).getAttribute("value")).isEqualTo("12.000");
        fill("brand", "Đổi thương hiệu, giữ nguyên giá"); driver.findElement(By.id("save-beverage")).click();
        wait.until(d -> d.getCurrentUrl().endsWith("/beverages"));
        assertThat(beverages.findById(coke.getId()).orElseThrow().getBrand()).isEqualTo("Đổi thương hiệu, giữ nguyên giá");
        go("/beverages/" + coke.getId() + "/edit"); visible("beverage-form");
        String exact = "99999999999999999.99"; fill("price", exact); driver.findElement(By.id("save-beverage")).click();
        wait.until(d -> d.getCurrentUrl().endsWith("/beverages"));
        assertThat(beverages.findById(coke.getId()).orElseThrow().getPrice().getNumber().numberValueExact(BigDecimal.class)).isEqualByComparingTo(exact);
        wait.until(d -> d.findElement(By.cssSelector("tr[data-item-id='" + coke.getId() + "']")).getText().contains("99.999.999.999.999.999,99"));
        go("/beverages/" + coke.getId() + "/edit"); visible("beverage-form");
        assertThat(driver.findElement(By.id("price")).getAttribute("value")).isEqualTo("99.999.999.999.999.999,99");
    }

    @Test void receiptHistoryPaginatesWithinTheSelectedBeverage() {
        login(manager); go("/inventory?q=" + coke.getCode()); visible("stock-rows");
        Object prepared = ((JavascriptExecutor) driver).executeAsyncScript("""
                const beverageId = arguments[0], done = arguments[arguments.length - 1];
                (async () => {
                    const csrf = await fetch('/api/csrf').then(r => r.json());
                    for (let i = 0; i < 21; i++) {
                        const response = await fetch('/api/inventory/receipts', {method: 'POST',
                            headers: {'Content-Type': 'application/json', [csrf.headerName]: csrf.token},
                            body: JSON.stringify({beverageId, quantity: 1})});
                        if (!response.ok) throw new Error('Receipt fixture HTTP ' + response.status);
                    }
                    done('ready');
                })().catch(error => done(error.message));
                """, coke.getId().toString());
        assertThat(prepared).isEqualTo("ready");
        driver.findElement(By.cssSelector("[data-history='" + coke.getId() + "']")).click();
        wait.until(d -> d.findElement(By.id("history-page")).getText().equals("Trang 1"));
        assertThat(driver.findElements(By.cssSelector("#receipt-rows tr"))).hasSize(20);
        assertThat(driver.findElement(By.id("history-prev")).isEnabled()).isFalse();
        driver.findElement(By.id("history-next")).click();
        wait.until(d -> d.findElement(By.id("history-page")).getText().equals("Trang 2"));
        assertThat(driver.findElements(By.cssSelector("#receipt-rows tr"))).hasSize(1);
        assertThat(driver.findElement(By.id("receipt-rows")).getText()).contains(coke.getCode()).doesNotContain(sprite.getCode());
        assertThat(driver.findElement(By.id("history-next")).isEnabled()).isFalse();
        driver.findElement(By.id("history-prev")).click();
        wait.until(d -> d.findElement(By.id("history-page")).getText().equals("Trang 1"));
        assertThat(driver.findElements(By.cssSelector("#receipt-rows tr"))).hasSize(20);
    }

    private void login(String name) {
        go("/login"); fill("username", name); fill("password", "ui-password");
        driver.findElement(By.cssSelector("button[type=submit]")).click();
        wait.until(d -> d.getCurrentUrl().equals("http://localhost:" + port + "/"));
    }
    private void logout() { driver.findElement(By.cssSelector("header button[type=submit]")).click(); wait.until(d -> d.getCurrentUrl().contains("/login?logout")); }
    private void go(String path) { driver.get("http://localhost:" + port + path); }
    private WebElement visible(String elementId) { return wait.until(d -> { var e = d.findElement(By.id(elementId)); return e.isDisplayed() ? e : null; }); }
    private void fill(String elementId, String value) { var input = driver.findElement(By.id(elementId)); input.clear(); input.sendKeys(value); }
    private void fillDrink(String code, String name, String price) {
        fill("code", code); fill("name", name); new Select(driver.findElement(By.id("type"))).selectByValue("SOFT_DRINK");
        fill("brand", "Coca-Cola"); fill("volumeMl", "330"); new Select(driver.findElement(By.id("packaging"))).selectByValue("CAN"); fill("price", price);
    }
    private void createDrink(String code, String name, String price) {
        go("/beverages/new"); visible("beverage-form"); fillDrink(code, name, price);
        driver.findElement(By.id("save-beverage")).click(); wait.until(d -> d.getCurrentUrl().endsWith("/beverages"));
        wait.until(d -> d.findElement(By.id("beverage-rows")).getText().contains(code));
    }
    private void selectComponent(int index, String beverageId, String units) {
        var row = driver.findElements(By.cssSelector(".component-row")).get(index);
        new Select(row.findElement(By.name("beverageId"))).selectByValue(beverageId);
        var input = row.findElement(By.name("units")); input.clear(); input.sendKeys(units);
    }
    private void receiveThroughUi(Beverage drink, int quantity) {
        go("/inventory?q=" + drink.getCode());
        wait.until(d -> !d.findElements(By.cssSelector("[data-receive='" + drink.getId() + "']")).isEmpty());
        driver.findElement(By.cssSelector("[data-receive='" + drink.getId() + "']")).click(); visible("receive-dialog");
        fill("receive-quantity", String.valueOf(quantity)); driver.findElement(By.id("receive-submit")).click();
        wait.until(d -> !d.findElement(By.id("receive-dialog")).isDisplayed());
        wait.until(d -> d.findElement(By.cssSelector("[data-stock='" + drink.getId() + "']")).getText().equals(String.valueOf(quantity)));
        wait.until(d -> d.findElement(By.id("receipt-rows")).getText().contains(String.valueOf(quantity)));
    }
    private void add(String itemId, String query, int quantity) {
        if (!driver.getCurrentUrl().contains("/sales")) go("/sales?q=" + query);
        else { fill("sale-search", query); driver.findElement(By.cssSelector("#sale-search-form button[type=submit]")).click(); }
        wait.until(d -> !d.findElements(By.cssSelector("[data-add-id='" + itemId + "']")).isEmpty());
        wait.until(d -> d.findElement(By.cssSelector("[data-add-id='" + itemId + "']")).isEnabled());
        fill("add-quantity-" + itemId, String.valueOf(quantity)); driver.findElement(By.cssSelector("[data-add-id='" + itemId + "']")).click();
        wait.until(d -> !d.findElements(By.cssSelector("[data-cart-id='" + itemId + "']")).isEmpty());
        wait.until(d -> d.findElement(By.id("review-sale")).isEnabled());
    }
    private void cartTotal(String expected) { wait.until(d -> d.findElement(By.id("cart-total")).getText().equals(expected)); }
    private long orderCount() { return orders.findAll(Pageable.unpaged()).stream().count(); }
    private int stock(Beverage drink) { return inventory.findByProductIdentifier(drink.getId()).orElseThrow().getQuantity().getAmount().intValueExact(); }
    private void setStock(Beverage drink, int quantity) {
        transactions.executeWithoutResult(status -> { var item = inventory.findByProductIdentifier(drink.getId()).orElseThrow(); item.decreaseQuantity(item.getQuantity()); item.increaseQuantity(Quantity.of(quantity)); inventory.save(item); });
    }
    private void assertNoPageOverflow() { assertThat(((Number) ((JavascriptExecutor) driver).executeScript("return document.documentElement.scrollWidth - window.innerWidth")).longValue()).isLessThanOrEqualTo(1); }
    private void screenshot(String name) throws Exception {
        Path directory = Path.of("target", "business-screenshots"); Files.createDirectories(directory);
        Files.write(directory.resolve(name), ((TakesScreenshot) driver).getScreenshotAs(OutputType.BYTES));
    }
}
