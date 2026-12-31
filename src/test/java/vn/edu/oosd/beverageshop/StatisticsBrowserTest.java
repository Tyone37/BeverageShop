package vn.edu.oosd.beverageshop;

import static org.assertj.core.api.Assertions.assertThat;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.*;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.salespointframework.order.Cart;
import org.salespointframework.time.BusinessTime;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import vn.edu.oosd.beverageshop.catalog.BeverageCatalog;
import vn.edu.oosd.beverageshop.combo.ComboCatalog;
import vn.edu.oosd.beverageshop.order.CartService;
import vn.edu.oosd.beverageshop.order.CheckoutService;

@Tag("selenium")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"demo.manager-password=test-manager-password", "demo.staff-password=test-staff-password"})
@ActiveProfiles({"demo", "test"})
class StatisticsBrowserTest {
    @LocalServerPort int port;
    @Autowired CartService carts;
    @Autowired CheckoutService checkout;
    @Autowired BeverageCatalog beverages;
    @Autowired ComboCatalog combos;
    @Autowired BusinessTime time;

    @Test void managerOpensDayMonthAndDrillsDownToCompletedOrder() throws Exception {
        String orderId;
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken("staff01", "", List.of(new SimpleGrantedAuthority("ROLE_STAFF"))));
        SecurityContextHolder.setContext(context);
        try {
            Cart cart = new Cart();
            carts.add(cart, combos.findByCategory("demo-bootstrap").stream().findFirst().orElseThrow().getId(), 2);
            carts.add(cart, beverages.findByCode("DEMO-COCA330").orElseThrow().getId(), 1);
            var quote = checkout.review(cart);
            orderId = checkout.confirm(cart, quote.requestKey(), quote.quoteVersion()).orderId();
        } finally { SecurityContextHolder.clearContext(); }
        var today = time.getTime().toLocalDate();
        var options = new ChromeOptions(); options.addArguments("--headless=new", "--no-sandbox", "--disable-dev-shm-usage", "--window-size=1280,1000");
        WebDriver driver = new ChromeDriver(options);
        try {
            var wait = new WebDriverWait(driver, Duration.ofSeconds(10)); wait.ignoring(StaleElementReferenceException.class);
            String base = "http://localhost:" + port;
            driver.get(base + "/login"); driver.findElement(By.id("username")).sendKeys("manager");
            driver.findElement(By.id("password")).sendKeys("test-manager-password"); driver.findElement(By.cssSelector("button[type=submit]")).click();
            wait.until(d -> !d.findElements(By.linkText("Thống kê doanh thu")).isEmpty());
            driver.findElement(By.linkText("Thống kê doanh thu")).click();
            wait.until(d -> !d.findElements(By.id("revenue")).isEmpty());
            assertThat(driver.findElement(By.id("revenue")).getText()).isEqualTo("76.000,00");
            assertThat(driver.findElement(By.id("order-count")).getText()).isEqualTo("1");
            screenshot(driver, "daily.png");
            driver.findElement(By.linkText(orderId)).click();
            wait.until(d -> d.findElement(By.tagName("h1")).getText().equals("Chi tiết đơn hàng"));
            driver.get(base + "/statistics?period=month&month=" + YearMonth.from(today));
            assertThat(driver.findElements(By.cssSelector("tbody tr"))).hasSize(today.lengthOfMonth());
            assertThat(driver.findElement(By.id("revenue")).getText()).isEqualTo("76.000,00");
            screenshot(driver, "monthly.png");
            driver.manage().window().setSize(new Dimension(390, 844)); screenshot(driver, "monthly-mobile.png");
            assertThat(((Number) ((JavascriptExecutor) driver).executeScript("return document.documentElement.scrollWidth-window.innerWidth")).longValue()).isLessThanOrEqualTo(1);
            driver.findElement(By.linkText(today.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")))).click();
            wait.until(d -> d.getCurrentUrl().contains("period=day"));
            assertThat(driver.findElement(By.id("revenue")).getText()).isEqualTo("76.000,00");
        } finally { driver.quit(); }
    }

    private void screenshot(WebDriver driver, String name) throws Exception {
        Path directory = Path.of("target", "statistics-screenshots"); Files.createDirectories(directory);
        Files.write(directory.resolve(name), ((TakesScreenshot) driver).getScreenshotAs(OutputType.BYTES));
    }
}
