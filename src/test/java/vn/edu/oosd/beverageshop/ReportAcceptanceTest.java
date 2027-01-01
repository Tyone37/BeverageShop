package vn.edu.oosd.beverageshop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.javamoney.moneta.Money;
import org.junit.jupiter.api.*;
import org.salespointframework.inventory.UniqueInventoryItem;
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
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.oosd.beverageshop.catalog.*;
import vn.edu.oosd.beverageshop.combo.*;
import vn.edu.oosd.beverageshop.inventory.BeverageInventory;
import vn.edu.oosd.beverageshop.order.*;
import vn.edu.oosd.beverageshop.statistics.StatisticsService;

/** Exact inputs from report table 6.2. HTTP + committed transactions; no outer test transaction. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReportAcceptanceTest {
    @Autowired MockMvc mvc;
    @Autowired UserAccountManagement users;
    @Autowired BeverageCatalog beverages;
    @Autowired ComboCatalog combos;
    @Autowired BeverageInventory inventory;
    @Autowired CheckoutRequestRepository requests;
    @Autowired TransactionTemplate transactions;
    @Autowired EntityManager entities;
    @MockitoSpyBean OrderManagement<Order> orders;
    @MockitoSpyBean SaleLineSnapshotRepository snapshots;
    MockHttpSession manager, staff;
    String staffName, suffix;
    Beverage coke, sprite;
    Combo combo;

    @BeforeEach void setup() throws Exception {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        String managerName = "tc-manager-" + suffix;
        staffName = "tc-staff-" + suffix;
        users.create(managerName, UnencryptedPassword.of("test-password"), Role.of("MANAGER"));
        users.create(staffName, UnencryptedPassword.of("test-password"), Role.of("STAFF"));
        transactions.executeWithoutResult(status -> {
            coke = beverage("TC-C-" + suffix, "Coca-Cola", 12000, 20);
            sprite = beverage("TC-S-" + suffix, "Sprite", 10000, 15);
            combo = combos.save(new Combo("Bộ giải khát", Money.of(32000, "VND"),
                    List.of(new ComboItem(coke, 2), new ComboItem(sprite, 1))));
        });
        manager = login(managerName); staff = login(staffName);
    }

    @Test @DisplayName("TC-01: STAFF cannot create/update products or receive stock")
    void tc01_staffWriteEndpointsReturn403() throws Exception {
        String form = """
                {"code":"NEW-%s","name":"Nước mới","price":15000,"type":"WATER",
                 "brand":"Test","volumeMl":330,"packaging":"CAN","active":true}
                """.formatted(suffix);
        error(post("/api/beverages"), staff, form, 403, "ACCESS_DENIED");
        error(put("/api/beverages/" + coke.getId()), staff, form.replace("NEW-" + suffix, coke.getCode()), 403, "ACCESS_DENIED");
        error(patch("/api/beverages/" + coke.getId() + "/price"), staff, "{\"price\":15000}", 403, "ACCESS_DENIED");
        error(patch("/api/beverages/" + coke.getId() + "/active"), staff, "{\"active\":false}", 403, "ACCESS_DENIED");
        String comboForm = """
                {"code":"CB-%s","name":"Cặp Coca","price":22000,"active":true,
                 "items":[{"beverageId":"%s","units":2}]}
                """.formatted(suffix, coke.getId());
        error(post("/api/combos"), staff, comboForm, 403, "ACCESS_DENIED");
        error(put("/api/combos/" + combo.getId()), staff, comboForm, 403, "ACCESS_DENIED");
        error(patch("/api/combos/" + combo.getId() + "/active"), staff, "{\"active\":false}", 403, "ACCESS_DENIED");
        error(post("/api/inventory/receipts"), staff, receipt(5), 403, "ACCESS_DENIED");
        assertThat(beverages.findByCode("NEW-" + suffix)).isEmpty();
        mvc.perform(get("/api/beverages/" + coke.getId()).session(manager))
                .andExpect(jsonPath("$.price").value(12000)).andExpect(jsonPath("$.active").value(true));
        stock(20, 15);
        mvc.perform(get("/api/inventory/receipts").session(manager).param("beverageId", coke.getId().toString()))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test @DisplayName("TC-02: 2 Coca + 1 Sprite = 34000 VND")
    void tc02_retailCartTotals34000() throws Exception {
        add(coke.getId().toString(), 2); add(sprite.getId().toString(), 1);
        String cart = readCart();
        assertThat(((Number) JsonPath.read(cart, "$.total")).intValue()).isEqualTo(34000);
        List<Number> cocaTotals = JsonPath.read(cart, "$..lines[?(@.itemId == '%s')].lineTotal".formatted(coke.getId()));
        List<Number> spriteTotals = JsonPath.read(cart, "$..lines[?(@.itemId == '%s')].lineTotal".formatted(sprite.getId()));
        assertThat(cocaTotals).singleElement().satisfies(n -> assertThat(n.intValue()).isEqualTo(24000));
        assertThat(spriteTotals).singleElement().satisfies(n -> assertThat(n.intValue()).isEqualTo(10000));
        stock(20, 15);
    }

    @Test @DisplayName("TC-03: 0 and -2 rejected in cart and receipts, with error messages")
    void tc03_zeroAndMinusTwoRejectedWithoutMutation() throws Exception {
        for (int quantity : List.of(0, -2)) {
            error(post("/api/cart/items"), staff, item(coke.getId().toString(), quantity), 400, "INVALID_INPUT");
            error(post("/api/inventory/receipts"), manager, receipt(quantity), 400, "INVALID_INPUT");
        }
        assertThat((List<?>) JsonPath.read(readCart(), "$.lines")).isEmpty();
        stock(20, 15);
        mvc.perform(get("/api/inventory/receipts").session(manager).param("beverageId", coke.getId().toString()))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test @DisplayName("TC-04: NG02 stock 2, quantity 3 rejected; cart and stock preserved")
    void tc04_ng02CannotSellThreeFromTwo() throws Exception {
        Beverage ng02 = transactions.execute(status -> beverage("NG02", "Nước NG02", 10000, 2));
        add(ng02.getId().toString(), 3);
        String before = readCart();
        String failure = error(post("/api/checkout/confirm"), staff, review(), 409, "INSUFFICIENT_STOCK");
        assertThat((String) JsonPath.read(failure, "$.message")).contains("NG02", "3", "2");
        assertThat(readCart()).isEqualTo(before);
        assertThat(stockOf(ng02)).isEqualTo(2);
        mvc.perform(get("/orders").session(staff)).andExpect(model().attribute("orders", List.of()));
    }

    @Test @DisplayName("TC-05: mixed sale 76000, COMPLETED, stock 15/13, empty cart")
    void tc05_mixedSaleCompletesAndClearsCart() throws Exception {
        add(combo.getId().toString(), 2); add(coke.getId().toString(), 1);
        String sale = json(post("/api/checkout/confirm"), staff, review(), 200);
        assertThat((String) JsonPath.read(sale, "$.status")).isEqualTo("COMPLETED");
        assertThat(((Number) JsonPath.read(sale, "$.total")).intValue()).isEqualTo(76000);
        String id = JsonPath.read(sale, "$.orderId");
        transactions.executeWithoutResult(status -> assertThat(orders.get(Order.OrderIdentifier.of(id)).orElseThrow().isCompleted()).isTrue());
        assertThat(detail(id).order().total()).isEqualByComparingTo("76000");
        stock(15, 13);
        assertThat((List<?>) JsonPath.read(readCart(), "$.lines")).isEmpty();
    }

    @Test @DisplayName("TC-06: payment/persistence failures roll back order, snapshots and stock")
    void tc06_failuresRollBackCommittedState() throws Exception {
        add(combo.getId().toString(), 2); add(coke.getId().toString(), 1);
        String before = readCart();
        for (String failure : List.of("payment", "snapshot", "completion")) {
            String confirmation = review();
            long count = orders.findAll(Pageable.unpaged()).getTotalElements();
            long snapshotCount = snapshots.count();
            try {
                if (failure.equals("payment")) doReturn(false).when(orders).payOrder(any());
                if (failure.equals("snapshot")) doThrow(new IllegalStateException("TC-06 snapshot failure")).when(snapshots).saveAllAndFlush(any());
                if (failure.equals("completion")) doThrow(new IllegalStateException("TC-06 completion failure")).when(orders).completeOrder(any());
                error(post("/api/checkout/confirm"), staff, confirmation,
                        failure.equals("payment") ? 409 : 500, failure.equals("payment") ? "PAYMENT_FAILED" : "TRANSACTION_FAILED");
                stock(20, 15);
                assertThat(orders.findAll(Pageable.unpaged()).getTotalElements()).isEqualTo(count);
                assertThat(snapshots.count()).isEqualTo(snapshotCount);
                UUID key = UUID.fromString(JsonPath.read(confirmation, "$.requestKey"));
                assertThat(requests.findById(key).orElseThrow().getOrder()).isNull();
                assertThat(readCart()).isEqualTo(before);
            } finally { reset(orders, snapshots); }
        }
    }

    @Test @DisplayName("TC-07: historic 12000 survives price 15000 and deactivation")
    void tc07_historicalPriceSurvivesEditAndDeactivation() throws Exception {
        add(coke.getId().toString(), 1);
        String id = JsonPath.read(json(post("/api/checkout/confirm"), staff, review(), 200), "$.orderId");
        json(patch("/api/beverages/" + coke.getId() + "/price"), manager, "{\"price\":15000}", 200);
        json(patch("/api/beverages/" + coke.getId() + "/active"), manager, "{\"active\":false}", 200);
        mvc.perform(get("/api/beverages/" + coke.getId()).session(manager))
                .andExpect(jsonPath("$.price").value(15000)).andExpect(jsonPath("$.active").value(false));
        var old = detail(id);
        assertThat(old.order().total()).isEqualByComparingTo("12000");
        assertThat(old.lines()).singleElement().satisfies(line -> assertThat(line.unitPrice()).isEqualByComparingTo("12000"));
        mvc.perform(get("/orders/" + id).session(staff)).andExpect(content().string(org.hamcrest.Matchers.containsString("12.000,00")));
        error(post("/api/cart/items"), staff, item(coke.getId().toString(), 1), 409, "PRODUCT_INACTIVE");
        assertThat((List<?>) JsonPath.read(readCart(), "$.lines")).isEmpty();
        stock(19, 15);
    }

    @Test @DisplayName("TC-08: 76000 + 24000 COMPLETED, exclude 35000 CANCELED; manager only")
    void tc08_dailyRevenueExactly100000ManagerOnly() throws Exception {
        // Fixed historical date avoids wall-clock midnight and other tests' sales.
        seedRevenue("76000", false, "2060-06-15T08:00:00");
        seedRevenue("24000", false, "2060-06-15T10:00:00");
        String canceled = seedRevenue("35000", true, "2060-06-15T11:00:00");
        var result = mvc.perform(get("/statistics").session(manager).param("date", "2060-06-15"))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("100.000,00")))
                .andReturn();
        var report = (StatisticsService.Report) result.getModelAndView().getModel().get("report");
        assertThat(report.count()).isEqualTo(2);
        assertThat(report.revenue()).isEqualByComparingTo("100000");
        assertThat(report.orders()).hasSize(2).noneMatch(row -> row.id().equals(canceled));
        mvc.perform(get("/statistics").session(staff).param("date", "2060-06-15"))
                .andExpect(status().isForbidden()).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("100.000,00"))));
    }

    private Beverage beverage(String code, String name, int price, int stock) {
        var beverage = beverages.save(new Beverage(code, name, Money.of(price, "VND"), BeverageType.SOFT_DRINK, "Test", 330, PackagingType.CAN));
        inventory.save(new UniqueInventoryItem(beverage, Quantity.of(stock)));
        return beverage;
    }
    private MockHttpSession login(String name) throws Exception {
        return (MockHttpSession) mvc.perform(formLogin().user(name).password("test-password"))
                .andExpect(authenticated().withUsername(name)).andReturn().getRequest().getSession(false);
    }
    private String json(MockHttpServletRequestBuilder request, MockHttpSession session, String body, int status) throws Exception {
        return mvc.perform(request.session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(status)).andReturn().getResponse().getContentAsString();
    }
    private String error(MockHttpServletRequestBuilder request, MockHttpSession session, String body, int status, String code) throws Exception {
        String response = json(request, session, body, status);
        assertThat((String) JsonPath.read(response, "$.code")).isEqualTo(code);
        assertThat((String) JsonPath.read(response, "$.message")).isNotBlank();
        return response;
    }
    private String item(String id, int quantity) { return "{\"itemId\":\"" + id + "\",\"quantity\":" + quantity + "}"; }
    private String receipt(int quantity) { return "{\"beverageId\":\"" + coke.getId() + "\",\"quantity\":" + quantity + "}"; }
    private void add(String id, int quantity) throws Exception { json(post("/api/cart/items"), staff, item(id, quantity), 200); }
    private String readCart() throws Exception {
        return mvc.perform(get("/api/cart").session(staff)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }
    private String review() throws Exception {
        String quote = json(post("/api/checkout/review"), staff, "", 200);
        return "{\"requestKey\":\"" + JsonPath.read(quote, "$.requestKey") + "\",\"quoteVersion\":\"" + JsonPath.read(quote, "$.quoteVersion") + "\"}";
    }
    private int stockOf(Beverage beverage) {
        return inventory.findByProductIdentifier(beverage.getId()).orElseThrow().getQuantity().getAmount().intValueExact();
    }
    private void stock(int coca, int spr) { assertThat(stockOf(coke)).isEqualTo(coca); assertThat(stockOf(sprite)).isEqualTo(spr); }
    private OrderQueryService.Detail detail(String id) throws Exception {
        return (OrderQueryService.Detail) mvc.perform(get("/orders/" + id).session(staff)).andExpect(status().isOk())
                .andReturn().getModelAndView().getModel().get("detail");
    }
    private String seedRevenue(String amount, boolean canceled, String timestamp) {
        return transactions.execute(status -> {
            Order order = new BeverageOrder(users.findByUsername(staffName).orElseThrow().getId());
            var item = beverages.findById(coke.getId()).orElseThrow(); item.changePrice(Money.of(new java.math.BigDecimal(amount), "VND"));
            order.addOrderLine(item, Quantity.of(1)); order.setPaymentMethod(Cash.CASH); order = orders.save(order);
            if (canceled) orders.cancelOrder(order, "TC-08 fixture");
            else { assertThat(orders.payOrder(order)).isTrue(); orders.completeOrder(order); }
            entities.flush();
            assertThat(order.getOrderStatus().name()).isEqualTo(canceled ? "CANCELED" : "COMPLETED");
            entities.createQuery("update Order o set o.dateCreated = :time where o.id = :id")
                    .setParameter("time", LocalDateTime.parse(timestamp)).setParameter("id", order.getId()).executeUpdate();
            entities.clear();
            return order.getId().toString();
        });
    }
}
