package vn.edu.oosd.beverageshop;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import jakarta.persistence.EntityManager;
import java.time.*;
import java.util.List;
import java.util.UUID;
import org.javamoney.moneta.Money;
import org.junit.jupiter.api.*;
import org.salespointframework.order.Order;
import org.salespointframework.order.OrderManagement;
import org.salespointframework.payment.Cash;
import org.salespointframework.quantity.Quantity;
import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.TestSecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.oosd.beverageshop.catalog.*;
import vn.edu.oosd.beverageshop.order.*;
import vn.edu.oosd.beverageshop.statistics.StatisticsService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class StatisticsTest {
    @Autowired StatisticsService statistics;
    @Autowired OrderQueryService queries;
    @Autowired OrderManagement<Order> orders;
    @Autowired UserAccountManagement users;
    @Autowired BeverageCatalog beverages;
    @Autowired EntityManager entities;
    @Autowired MockMvc mvc;
    String manager, staff;
    Beverage beverage;

    @BeforeEach void setup() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        manager = "stats-manager-" + suffix; staff = "stats-staff-" + suffix;
        users.create(manager, UnencryptedPassword.of("test-password"), Role.of("MANAGER"));
        users.create(staff, UnencryptedPassword.of("test-password"), Role.of("STAFF"));
        beverage = beverages.save(new Beverage("STAT-" + suffix, "Nước", Money.of(10000, "VND"), BeverageType.WATER, "Test", 500, PackagingType.BOTTLE));
        authenticate(manager, "MANAGER");
    }

    @AfterEach void cleanup() { TestSecurityContextHolder.clearContext(); }

    @Test void sumsOnlyCompletedOrdersAndPreservesDecimalAmountsAndHistoricalPrices() {
        seed("2040-02-10T08:00:00", "76000", "COMPLETED");
        seed("2040-02-10T10:00:00", "24000.50", "COMPLETED");
        seed("2040-02-10T11:00:00", "35000", "CANCELED");
        seed("2040-02-10T12:00:00", "90000", "OPEN");
        seed("2040-02-10T13:00:00", "80000", "PAID");
        var changed = beverages.findById(beverage.getId()).orElseThrow();
        changed.changePrice(Money.of(999999, "VND")); beverages.save(changed);
        var report = statistics.dailyRevenue(LocalDate.of(2040, 2, 10));
        assertThat(report.count()).isEqualTo(2);
        assertThat(report.revenue()).isEqualByComparingTo("100000.50");
        assertThat(report.orders()).hasSize(2);
    }

    @Test void dayIncludesMidnightButExcludesNextMidnight() {
        seed("2040-02-09T23:59:59", "1", "COMPLETED");
        seed("2040-02-10T00:00:00", "2", "COMPLETED");
        seed("2040-02-10T23:59:59.999999", "3", "COMPLETED");
        seed("2040-02-11T00:00:00", "4", "COMPLETED");
        var report = statistics.dailyRevenue(LocalDate.of(2040, 2, 10));
        assertThat(report.count()).isEqualTo(2);
        assertThat(report.revenue()).isEqualByComparingTo("5");
    }

    @Test void leapMonthContainsAllDaysAndExcludesAdjacentMonths() {
        seed("2040-01-31T23:59:59", "1", "COMPLETED");
        seed("2040-02-01T00:00:00", "10", "COMPLETED");
        seed("2040-02-29T23:59:59", "20", "COMPLETED");
        seed("2040-03-01T00:00:00", "40", "COMPLETED");
        var report = statistics.monthlyRevenue(YearMonth.of(2040, 2));
        assertThat(report.count()).isEqualTo(2);
        assertThat(report.revenue()).isEqualByComparingTo("30");
        assertThat(report.days()).hasSize(29);
        assertThat(report.days().get(1).count()).isZero();
        assertThat(report.days().getLast().revenue()).isEqualByComparingTo("20");
        assertThat(report.days().stream().map(StatisticsService.Day::revenue).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add))
                .isEqualByComparingTo(report.revenue());
    }

    @Test void decemberBoundaryAndEmptyPeriod() {
        seed("2040-12-31T23:59:59", "12000", "COMPLETED");
        seed("2041-01-01T00:00:00", "18000", "COMPLETED");
        assertThat(statistics.monthlyRevenue(YearMonth.of(2040, 12)).revenue()).isEqualByComparingTo("12000");
        var empty = statistics.monthlyRevenue(YearMonth.of(2041, 2));
        assertThat(empty.revenue()).isEqualByComparingTo("0");
        assertThat(empty.count()).isZero();
        assertThat(empty.days()).hasSize(28);
        assertThat(statistics.dailyRevenue(LocalDate.of(2041, 2, 1)).orders()).isEmpty();
    }

    @Test void staffCannotCallEitherServiceOrOpenReport() throws Exception {
        authenticate(staff, "STAFF");
        assertThatExceptionOfType(AccessDeniedException.class).isThrownBy(() -> statistics.dailyRevenue(LocalDate.of(2040, 2, 1)));
        assertThatExceptionOfType(AccessDeniedException.class).isThrownBy(() -> statistics.monthlyRevenue(YearMonth.of(2040, 2)));
        assertThatExceptionOfType(AccessDeniedException.class).isThrownBy(() -> queries.completedOrders(LocalDateTime.of(2040, 2, 1, 0, 0), LocalDateTime.of(2040, 3, 1, 0, 0)));
        mvc.perform(get("/statistics")).andExpect(status().isForbidden());
        mvc.perform(get("/statistics").param("period", "month").param("month", "2040-02")).andExpect(status().isForbidden());
        mvc.perform(get("/")).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("href=\"/statistics\""))));
    }

    @Test void lockedManagerAndAnonymousCannotReadRevenue() throws Exception {
        var locked = users.findByUsername(manager).orElseThrow(); locked.setEnabled(false); users.save(locked);
        assertThatExceptionOfType(AccessDeniedException.class).isThrownBy(() -> statistics.dailyRevenue(LocalDate.of(2040, 2, 1)));
        mvc.perform(get("/statistics")).andExpect(status().isForbidden());
        mvc.perform(get("/statistics").with(anonymous())).andExpect(status().is3xxRedirection());
    }

    @Test void rendersReportsAndRejectsInvalidDatesWithoutServerError() throws Exception {
        seed("2040-02-10T08:00:00", "76000", "COMPLETED");
        mvc.perform(get("/statistics").param("date", "2040-02-10")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("76.000,00")));
        mvc.perform(get("/statistics").param("period", "month").param("month", "2040-02"))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("29/02/2040")));
        for (String date : List.of("", "bad", "2041-02-29", "9999-12-31", "1899-01-01"))
            mvc.perform(get("/statistics").param("date", date)).andExpect(status().isBadRequest()).andExpect(model().attributeExists("error"));
        mvc.perform(get("/statistics").param("period", "month").param("month", "2040-13")).andExpect(status().isBadRequest());
        mvc.perform(get("/statistics").param("period", "year")).andExpect(status().isBadRequest());
        mvc.perform(get("/statistics")).andExpect(status().isOk());
    }

    private void seed(String timestamp, String price, String state) {
        Order order = new BeverageOrder(users.findByUsername(staff).orElseThrow().getId());
        var item = beverages.findById(beverage.getId()).orElseThrow(); item.changePrice(Money.of(new java.math.BigDecimal(price), "VND"));
        order.addOrderLine(item, Quantity.of(1)); order.setPaymentMethod(Cash.CASH); order = orders.save(order);
        if (state.equals("CANCELED")) orders.cancelOrder(order, "Kiểm thử thống kê");
        if (state.equals("PAID") || state.equals("COMPLETED")) orders.payOrder(order);
        if (state.equals("COMPLETED")) orders.completeOrder(order);
        entities.flush();
        // Chỉ fixture kiểm thử: đặt thời điểm lịch sử chính xác để kiểm tra biên kỳ.
        entities.createQuery("update Order o set o.dateCreated = :time where o.id = :id")
                .setParameter("time", LocalDateTime.parse(timestamp)).setParameter("id", order.getId()).executeUpdate();
        entities.clear();
    }

    private void authenticate(String username, String role) {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(username, "", List.of(new SimpleGrantedAuthority("ROLE_" + role))));
        TestSecurityContextHolder.setContext(context);
    }
}
