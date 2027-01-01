package vn.edu.oosd.beverageshop;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.*;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

@Tag("selenium")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AccountBrowserTest {
    @LocalServerPort int port;
    @Autowired UserAccountManagement users;

    @Test
    void managerCreatesEditsLocksAndUnlocksStaffThroughRealForms() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String manager = "browser-manager-" + suffix;
        String staff = "browser-staff-" + suffix;
        users.create(manager, UnencryptedPassword.of("browser-password"), Role.of("MANAGER"));
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--headless=new", "--no-sandbox", "--disable-dev-shm-usage", "--window-size=1280,900");
        WebDriver driver = new ChromeDriver(options);
        try {
            var wait = new WebDriverWait(driver, Duration.ofSeconds(10));
            wait.ignoring(StaleElementReferenceException.class);
            String base = "http://localhost:" + port;
            driver.get(base + "/login");
            screenshot(driver, "login-desktop.png");
            driver.findElement(By.id("username")).sendKeys(manager);
            driver.findElement(By.id("password")).sendKeys("browser-password");
            driver.findElement(By.cssSelector("button[type=submit]")).click();
            wait.until(d -> d.findElements(By.linkText("Quản lý nhân viên")).size() == 1);
            driver.findElement(By.linkText("Quản lý nhân viên")).click();
            driver.findElement(By.linkText("Thêm nhân viên")).click();
            fill(driver, "username", staff); fill(driver, "password", "staff-password");
            fill(driver, "lastName", "Hồ Thế"); fill(driver, "firstName", "Nguyên");
            fill(driver, "email", staff + "@example.com");
            screenshot(driver, "create-desktop.png");
            driver.findElement(By.cssSelector("main button[type=submit]")).click();
            wait.until(d -> d.getCurrentUrl().endsWith("/accounts"));
            assertThat(driver.findElement(By.tagName("body")).getText()).contains("Hồ Thế Nguyên", staff);
            driver.findElement(By.linkText("Sửa hồ sơ")).click();
            fill(driver, "firstName", "Nguyên mới");
            driver.findElement(By.cssSelector("main button[type=submit]")).click();
            wait.until(d -> d.getCurrentUrl().endsWith("/accounts"));
            assertThat(driver.findElement(By.tagName("body")).getText()).contains("Hồ Thế Nguyên mới");
            driver.findElement(By.cssSelector("main button[type=submit]")).click();
            wait.until(d -> d.findElement(By.tagName("body")).getText().contains("Đã khóa tài khoản"));
            assertThat(users.findByUsername(staff).orElseThrow().isEnabled()).isFalse();
            driver.findElement(By.cssSelector("main button[type=submit]")).click();
            wait.until(d -> d.findElement(By.tagName("body")).getText().contains("Đã mở khóa tài khoản"));
            assertThat(users.findByUsername(staff).orElseThrow().isEnabled()).isTrue();
            screenshot(driver, "accounts-desktop.png");
            driver.manage().window().setSize(new Dimension(390, 844));
            screenshot(driver, "accounts-mobile.png");
            long overflow = ((Number) ((JavascriptExecutor) driver).executeScript(
                    "return document.documentElement.scrollWidth - window.innerWidth")).longValue();
            assertThat(overflow).isLessThanOrEqualTo(1);
            driver.findElement(By.cssSelector("header button[type=submit]")).click();
            wait.until(d -> d.getCurrentUrl().contains("/login?logout"));
            driver.get(base + "/accounts");
            wait.until(d -> d.getCurrentUrl().endsWith("/login"));
        } finally { driver.quit(); }
    }

    private void fill(WebDriver driver, String id, String value) {
        WebElement input = driver.findElement(By.id(id)); input.clear(); input.sendKeys(value);
    }

    private void screenshot(WebDriver driver, String name) throws Exception {
        Path directory = Path.of("target", "account-screenshots");
        Files.createDirectories(directory);
        Files.write(directory.resolve(name), ((TakesScreenshot) driver).getScreenshotAs(OutputType.BYTES));
    }
}
