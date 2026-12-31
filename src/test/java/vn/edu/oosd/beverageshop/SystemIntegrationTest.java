package vn.edu.oosd.beverageshop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import vn.edu.oosd.beverageshop.order.OrderQueryService;
import vn.edu.oosd.beverageshop.statistics.StatisticsService;

/** D04: real login sessions and committed HTTP operations across all three members' modules. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SystemIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserAccountManagement users;
    MockHttpSession manager, seller, other;
    String suffix, username, beverage, combo;

    @BeforeEach
    void setup() throws Exception {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        String managerName = "d04-manager-" + suffix;
        // Only the initial manager is bootstrapped; all business fixtures go through HTTP.
        users.create(managerName, UnencryptedPassword.of("test-password"), Role.of("MANAGER"));
        manager = login(managerName);
        username = "d04-staff-" + suffix;
        seller = createStaff(username);
        other = createStaff("d04-other-" + suffix);
        beverage = JsonPath.read(json(post("/api/beverages"), manager, """
                {"code":"D04-%s","name":"Trà D04","type":"TEA","brand":"D04",
                 "volumeMl":330,"packaging":"CAN","price":12000,"active":true}
                """.formatted(suffix), 201), "$.itemId");
        combo = JsonPath.read(json(post("/api/combos"), manager, """
                {"code":"CB-%s","name":"Cặp trà D04","price":21000,"active":true,
                 "items":[{"beverageId":"%s","units":2}]}
                """.formatted(suffix, beverage), 201), "$.itemId");
        receive(10);
    }

    @Test
    void saleConnectsCatalogStockHistoryRevenueAndAccountLock() throws Exception {
        add(combo, 2);
        add(beverage, 1);
        String confirmation = review();
        String order = JsonPath.read(json(post("/api/checkout/confirm"), seller, confirmation, 200), "$.orderId");
        OrderQueryService.Detail detail = detail(seller, order);
        LocalDate date = detail.order().createdAt().toLocalDate();
        assertThat(detail.order().total()).isEqualByComparingTo("54000");
        assertThat(detail.lines()).hasSize(2);
        assertThat(detail.lines().stream().filter(line -> !line.components().isEmpty()).findFirst().orElseThrow()
                .components().getFirst().unitsPerCombo()).isEqualTo(2);
        stock(5);
        StatisticsService.Report daily = report(date, "day");
        assertThat(daily.orders()).anyMatch(row -> row.id().equals(order));
        assertThat(daily.count()).isEqualTo(daily.orders().size());
        assertThat(daily.revenue()).isEqualByComparingTo(daily.orders().stream()
                .map(OrderQueryService.Summary::total).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add));
        var monthly = report(date, "month");
        assertThat(monthly.orders()).anyMatch(row -> row.id().equals(order));
        var dayInMonth = monthly.days().stream().filter(day -> day.date().equals(date)).findFirst().orElseThrow();
        assertThat(dayInMonth.count()).isEqualTo(daily.count());
        assertThat(dayInMonth.revenue()).isEqualByComparingTo(daily.revenue());
        mvc.perform(get("/api/cart").session(seller)).andExpect(jsonPath("$.lines").isEmpty());

        // Retrying confirmation must not double-count revenue or deduct stock twice.
        json(post("/api/checkout/confirm"), seller, confirmation, 200);
        assertThat(report(date, "day").count()).isEqualTo(daily.count());
        assertThat(report(date, "day").revenue()).isEqualByComparingTo(daily.revenue());
        stock(5);
        mvc.perform(get("/orders/" + order).session(other)).andExpect(status().isNotFound());
        mvc.perform(get("/orders").param("q", order).session(other))
                .andExpect(model().attribute("orders", List.of()));
        mvc.perform(get("/statistics").session(seller)).andExpect(status().isForbidden());

        json(patch("/api/beverages/" + beverage + "/price"), manager, "{\"price\":99000}", 200);
        json(patch("/api/beverages/" + beverage + "/active"), manager, "{\"active\":false}", 200);
        assertThat(detail(manager, order)).isEqualTo(detail);
        assertThat(report(date, "day").revenue()).isEqualByComparingTo(daily.revenue());
        mvc.perform(get("/api/sale-items").session(seller))
                .andExpect(jsonPath("$[?(@.itemId == '%s')]".formatted(combo)).isEmpty());

        String staffId = users.findByUsername(username).orElseThrow().getId().toString();
        mvc.perform(post("/accounts/" + staffId + "/status").session(manager).with(csrf()).param("enabled", "false"))
                .andExpect(status().is3xxRedirection());
        for (String path : List.of("/api/cart", "/orders", "/orders/" + order)) {
            mvc.perform(get(path).session(seller)).andExpect(status().isForbidden());
        }
        assertThat(detail(manager, order)).isEqualTo(detail);
        assertThat(report(date, "day").revenue()).isEqualByComparingTo(daily.revenue());
    }

    @Test
    void failedSaleLeavesNoHistoryOrRevenueAndCanRecoverAfterReceipt() throws Exception {
        LocalDate date = LocalDate.now();
        StatisticsService.Report before = report(date, "day");
        add(combo, 6); // Needs 12 units; stock is 10.
        String confirmation = review();
        String failed = json(post("/api/checkout/confirm"), seller, confirmation, 409);
        assertThat((String) JsonPath.read(failed, "$.code")).isEqualTo("INSUFFICIENT_STOCK");
        stock(10);
        mvc.perform(get("/api/cart").session(seller)).andExpect(jsonPath("$.lines[0].quantity").value(6));
        mvc.perform(get("/orders").session(seller)).andExpect(model().attribute("orders", List.of()));
        assertThat(report(date, "day").count()).isEqualTo(before.count());
        assertThat(report(date, "day").revenue()).isEqualByComparingTo(before.revenue());
        receive(2);
        String order = JsonPath.read(json(post("/api/checkout/confirm"), seller, confirmation, 200), "$.orderId");
        stock(0);
        var saved = detail(seller, order);
        assertThat(saved.order().total()).isEqualByComparingTo("126000");
        assertThat(report(saved.order().createdAt().toLocalDate(), "day").orders())
                .anyMatch(row -> row.id().equals(order));
    }

    private MockHttpSession login(String name) throws Exception {
        return (MockHttpSession) mvc.perform(formLogin().user(name).password("test-password"))
                .andExpect(authenticated().withUsername(name)).andReturn().getRequest().getSession(false);
    }

    private MockHttpSession createStaff(String name) throws Exception {
        mvc.perform(post("/accounts").session(manager).with(csrf()).param("username", name)
                        .param("password", "test-password").param("firstName", "Nguyên").param("lastName", "Hồ Thế")
                        .param("email", name + "@example.test"))
                .andExpect(redirectedUrl("/accounts"));
        return login(name);
    }

    private String json(MockHttpServletRequestBuilder request, MockHttpSession session, String body, int code) throws Exception {
        return mvc.perform(request.session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(code)).andReturn().getResponse().getContentAsString();
    }

    private void receive(int quantity) throws Exception {
        json(post("/api/inventory/receipts"), manager,
                "{\"beverageId\":\"" + beverage + "\",\"quantity\":" + quantity + "}", 200);
    }

    private void add(String item, int quantity) throws Exception {
        json(post("/api/cart/items"), seller, "{\"itemId\":\"" + item + "\",\"quantity\":" + quantity + "}", 200);
    }

    private String review() throws Exception {
        String quote = json(post("/api/checkout/review"), seller, "", 200);
        return "{\"requestKey\":\"" + JsonPath.read(quote, "$.requestKey")
                + "\",\"quoteVersion\":\"" + JsonPath.read(quote, "$.quoteVersion") + "\"}";
    }

    private void stock(int quantity) throws Exception {
        String body = mvc.perform(get("/api/inventory").session(manager)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Integer> quantities = JsonPath.read(body, "$[?(@.beverageId == '%s')].quantity".formatted(beverage));
        assertThat(quantities).containsExactly(quantity);
    }

    private OrderQueryService.Detail detail(MockHttpSession session, String id) throws Exception {
        return (OrderQueryService.Detail) mvc.perform(get("/orders/" + id).session(session)).andExpect(status().isOk())
                .andReturn().getModelAndView().getModel().get("detail");
    }

    private StatisticsService.Report report(LocalDate date, String period) throws Exception {
        return (StatisticsService.Report) mvc.perform(get("/statistics").session(manager).param("period", period)
                        .param("date", date.toString()).param("month", java.time.YearMonth.from(date).toString()))
                .andExpect(status().isOk()).andReturn().getModelAndView().getModel().get("report");
    }
}
