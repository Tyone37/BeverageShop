package vn.edu.oosd.beverageshop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.javamoney.moneta.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.salespointframework.inventory.UniqueInventoryItem;
import org.salespointframework.order.Order;
import org.salespointframework.order.OrderManagement;
import org.salespointframework.quantity.Quantity;
import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.oosd.beverageshop.catalog.*;
import vn.edu.oosd.beverageshop.combo.*;
import vn.edu.oosd.beverageshop.inventory.BeverageInventory;
import vn.edu.oosd.beverageshop.order.*;
import org.salespointframework.time.BusinessTime;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser(username = "api-staff", roles = "STAFF")
class SalesApiTest {
    @Autowired MockMvc mvc;
    @Autowired BeverageCatalog beverages;
    @Autowired ComboCatalog combos;
    @Autowired BeverageInventory inventory;
    @Autowired UserAccountManagement users;
    @Autowired TransactionTemplate transactions;
    @Autowired OrderManagement<Order> orders;
    @Autowired OrderCancellationRepository cancellations;
    @Autowired SaleLineSnapshotRepository snapshots;
    @Autowired BusinessTime time;
    Beverage coke;
    Beverage sprite;
    Combo combo;

    @BeforeEach
    void setup() {
        for (String username : List.of("api-staff", "api-other", "api-manager")) {
            var user = users.findByUsername(username).orElseGet(() -> users.create(username,
                    UnencryptedPassword.of("test-password"), Role.of(username.endsWith("manager") ? "MANAGER" : "STAFF")));
            user.setEnabled(true);
            users.save(user);
        }
        transactions.executeWithoutResult(status -> {
            String suffix = UUID.randomUUID().toString().substring(0, 8);
            coke = beverages.save(new Beverage("API-A-" + suffix, "Coca-Cola", Money.of(12000, "VND"),
                    BeverageType.SOFT_DRINK, "Coca-Cola", 330, PackagingType.CAN));
            sprite = beverages.save(new Beverage("API-B-" + suffix, "Sprite", Money.of(10000, "VND"),
                    BeverageType.SOFT_DRINK, "Coca-Cola", 330, PackagingType.CAN));
            combo = combos.save(new Combo("Bộ giải khát", Money.of(32000, "VND"),
                    List.of(new ComboItem(coke, 2), new ComboItem(sprite, 1))));
            inventory.save(new UniqueInventoryItem(coke, Quantity.of(20)));
            inventory.save(new UniqueInventoryItem(sprite, Quantity.of(15)));
        });
    }

    @Test
    void cancelsReviewedSaleKeepsNewCartOnReplayAndExcludesRevenue() throws Exception {
        var session = new MockHttpSession();
        add(session, combo.getId().toString(), 2);
        String quote = review(session);
        String request = cancellation(quote);
        String canceled = mvc.perform(post("/api/checkout/cancel").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELED"))
                .andExpect(jsonPath("$.total").value(64000)).andReturn().getResponse().getContentAsString();
        String orderId = JsonPath.read(canceled, "$.orderId");
        mvc.perform(get("/api/cart").session(session)).andExpect(jsonPath("$.lines").isEmpty());
        mvc.perform(get("/orders/" + orderId)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Đã hủy")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Khách đổi ý")));
        add(session, coke.getId().toString(), 1);
        mvc.perform(post("/api/checkout/cancel").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isOk()).andExpect(jsonPath("$.orderId").value(orderId)).andExpect(jsonPath("$.replayed").value(true));
        mvc.perform(get("/api/cart").session(session)).andExpect(jsonPath("$.lines.length()").value(1));
        mvc.perform(post("/api/checkout/confirm").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(confirmation(quote)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_NOT_CANCELABLE"));
        // Cả báo cáo ngày/tháng đều không có mã đơn hủy.
        mvc.perform(get("/statistics").param("date", time.getTime().toLocalDate().toString()).with(user("api-manager").roles("MANAGER")))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(orderId))));
        mvc.perform(get("/statistics").param("period", "month").param("month", java.time.YearMonth.from(time.getTime()).toString())
                        .with(user("api-manager").roles("MANAGER")))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(orderId))));
        assertThat(stock()).isEqualTo(20);
    }

    @Test
    void persistedOpenCancellationEnforcesOwnerAndManagerAndRejectsPaid() throws Exception {
        String id = openOrder();
        mvc.perform(get("/orders/" + id)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"order-cancel-form\"")));
        mvc.perform(post("/api/orders/" + id + "/cancel").with(user("api-other").roles("STAFF")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Khách đổi ý\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
        mvc.perform(post("/api/orders/" + id + "/cancel").with(user("api-manager").roles("MANAGER")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Quản lý hủy\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELED"));
        mvc.perform(post("/api/orders/" + id + "/cancel").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Thử lại\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.replayed").value(true));
        assertThat(cancellations.findById(id).orElseThrow().getCanceledBy()).isEqualTo("api-manager");
        String paid = openOrder();
        transactions.executeWithoutResult(status -> {
            var order = orders.get(Order.OrderIdentifier.of(paid)).orElseThrow();
            order.setPaymentMethod(org.salespointframework.payment.Cash.CASH);
            orders.payOrder(order);
        });
        mvc.perform(post("/api/orders/" + paid + "/cancel").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Thử hủy\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_NOT_CANCELABLE"));
        assertThat(cancellations.findById(paid)).isEmpty();
        assertThat(stock()).isEqualTo(20);
    }

    @Test
    void cancellationRequiresCsrfValidReasonVersionAndActiveSeller() throws Exception {
        var session = new MockHttpSession();
        add(session, coke.getId().toString(), 1);
        String quote = review(session);
        mvc.perform(post("/api/checkout/cancel").session(session).contentType(MediaType.APPLICATION_JSON).content(cancellation(quote)))
                .andExpect(status().isForbidden());
        for (String reason : List.of("", "   ", "x".repeat(256))) {
            mvc.perform(post("/api/checkout/cancel").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                            .content(confirmation(quote).replace("}", ",\"reason\":\"" + reason + "\"}")))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/checkout/cancel").session(session).with(user("api-other").roles("STAFF")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(cancellation(quote)))
                .andExpect(status().isForbidden());
        var seller = users.findByUsername("api-staff").orElseThrow(); seller.setEnabled(false); users.save(seller);
        mvc.perform(post("/api/checkout/cancel").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(cancellation(quote)))
                .andExpect(status().isForbidden());
        assertThat(stock()).isEqualTo(20);
    }

    @Test
    void cancellationRequotesAfterPriceChangeAndRejectsCompletedSale() throws Exception {
        var session = new MockHttpSession();
        add(session, coke.getId().toString(), 1);
        String quote = review(session);
        transactions.executeWithoutResult(status -> {
            var updated = beverages.findById(coke.getId()).orElseThrow(); updated.changePrice(Money.of(15000, "VND")); beverages.save(updated);
        });
        String refreshed = mvc.perform(post("/api/checkout/cancel").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(cancellation(quote)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("QUOTE_CHANGED"))
                .andExpect(jsonPath("$.quote.total").value(15000)).andReturn().getResponse().getContentAsString();
        String newQuote = "{\"requestKey\":\"" + JsonPath.read(refreshed, "$.quote.requestKey")
                + "\",\"quoteVersion\":\"" + JsonPath.read(refreshed, "$.quote.quoteVersion") + "\"}";
        mvc.perform(post("/api/checkout/confirm").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(newQuote))
                .andExpect(status().isOk());
        mvc.perform(post("/api/checkout/cancel").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(cancellation(newQuote)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_NOT_CANCELABLE"));
        assertThat(stock()).isEqualTo(19);
    }

    private String openOrder() {
        return transactions.execute(status -> OrderTestFixtures.open(orders, snapshots,
                users.findByUsername("api-staff").orElseThrow(), coke));
    }

    private String cancellation(String quote) {
        return confirmation(quote).replace("}", ",\"reason\":\"Khách đổi ý\"}");
    }

    @Test
    void listsSellableItemsAndExcludesCombosWithInactiveComponents() throws Exception {
        mvc.perform(get("/api/sale-items")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.itemId == '%s')]".formatted(combo.getId())).isNotEmpty());
        transactions.executeWithoutResult(status -> {
            var updated = beverages.findById(coke.getId()).orElseThrow();
            updated.setActive(false);
            beverages.save(updated);
        });
        mvc.perform(get("/api/sale-items")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.itemId == '%s')]".formatted(combo.getId())).isEmpty())
                .andExpect(jsonPath("$[?(@.itemId == '%s')]".formatted(coke.getId())).isEmpty());
    }

    @Test
    void completesSaleClearsCartAfterCommitAndKeepsNewCartOnReplay() throws Exception {
        var session = new MockHttpSession();
        add(session, combo.getId().toString(), 2);
        add(session, coke.getId().toString(), 1);
        String quote = review(session);
        String confirmation = confirmation(quote);
        String completed = mvc.perform(post("/api/checkout/confirm").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(confirmation))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.total").value(76000)).andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/cart").session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.lines").isEmpty());
        assertThat(stock()).isEqualTo(15);
        add(session, coke.getId().toString(), 1);
        mvc.perform(post("/api/checkout/confirm").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(confirmation))
                .andExpect(status().isOk()).andExpect(jsonPath("$.replayed").value(true))
                .andExpect(jsonPath("$.orderId").value((String) JsonPath.read(completed, "$.orderId")));
        mvc.perform(get("/api/cart").session(session)).andExpect(jsonPath("$.lines.length()").value(1));
        assertThat(stock()).isEqualTo(15);
    }

    @Test
    void returnsNewPersistedQuoteWhenPriceChangesAndAcceptsItOnNextConfirmation() throws Exception {
        var session = new MockHttpSession();
        add(session, coke.getId().toString(), 1);
        String old = review(session);
        transactions.executeWithoutResult(status -> {
            var updated = beverages.findById(coke.getId()).orElseThrow();
            updated.changePrice(Money.of(15000, "VND"));
            beverages.save(updated);
        });
        String response = mvc.perform(post("/api/checkout/confirm").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(confirmation(old)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("QUOTE_CHANGED"))
                .andExpect(jsonPath("$.quote.total").value(15000)).andReturn().getResponse().getContentAsString();
        String refreshed = "{\"requestKey\":\"" + JsonPath.read(response, "$.quote.requestKey")
                + "\",\"quoteVersion\":\"" + JsonPath.read(response, "$.quote.quoteVersion") + "\"}";
        mvc.perform(post("/api/checkout/confirm").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(refreshed))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(15000));
        assertThat(stock()).isEqualTo(19);
    }

    @Test
    void staffCanReadStockButCannotReceiveOrReadReceipts() throws Exception {
        mvc.perform(get("/api/inventory")).andExpect(status().isOk());
        mvc.perform(post("/api/inventory/receipts").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"beverageId\":\"" + coke.getId() + "\",\"quantity\":5}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mvc.perform(get("/api/inventory/receipts").param("beverageId", coke.getId().toString()))
                .andExpect(status().isForbidden());
        assertThat(stock()).isEqualTo(20);
    }

    @Test
    @WithMockUser(username = "api-manager", roles = "MANAGER")
    void managerCanReceiveAndReadReceiptHistory() throws Exception {
        mvc.perform(post("/api/inventory/receipts").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"beverageId\":\"" + coke.getId() + "\",\"quantity\":5}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.quantity").value(5));
        mvc.perform(get("/api/inventory/receipts").param("beverageId", coke.getId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        assertThat(stock()).isEqualTo(25);
    }

    @Test
    void rejectsFractionalZeroAndNegativeQuantitiesBeforeMutatingCart() throws Exception {
        var session = new MockHttpSession();
        for (String quantity : List.of("1.5", "0", "-1", "2147483648")) {
            mvc.perform(post("/api/cart/items").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"itemId\":\"" + coke.getId() + "\",\"quantity\":" + quantity + "}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        mvc.perform(get("/api/cart").session(session)).andExpect(jsonPath("$.lines").isEmpty());
    }

    @Test
    void enforcesCsrfAndProvidesTokenForFrontend() throws Exception {
        mvc.perform(post("/api/cart/items").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemId\":\"" + coke.getId() + "\",\"quantity\":1}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/csrf")).andExpect(status().isOk())
                .andExpect(jsonPath("$.headerName").isNotEmpty()).andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void isolatesSessionsAndResetsCartWhenAuthenticatedSellerChanges() throws Exception {
        var first = new MockHttpSession();
        var second = new MockHttpSession();
        add(first, coke.getId().toString(), 1);
        mvc.perform(get("/api/cart").session(second)).andExpect(jsonPath("$.lines").isEmpty());
        mvc.perform(get("/api/cart").session(first).with(user("api-other").roles("STAFF")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.lines").isEmpty());
    }

    @Test
    void failedCheckoutRetainsSessionCart() throws Exception {
        var session = new MockHttpSession();
        add(session, coke.getId().toString(), 21);
        String quote = review(session);
        mvc.perform(post("/api/checkout/confirm").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(confirmation(quote)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
        mvc.perform(get("/api/cart").session(session)).andExpect(jsonPath("$.lines[0].quantity").value(21));
        assertThat(stock()).isEqualTo(20);
    }

    @Test
    void authenticatesWithSalespointPasswordAndRejectsLockedAccountInExistingSession() throws Exception {
        mvc.perform(formLogin().user("api-staff").password("test-password"))
                .andExpect(authenticated().withUsername("api-staff"));
        var user = users.findByUsername("api-staff").orElseThrow();
        user.setEnabled(false);
        users.save(user);
        mvc.perform(get("/api/cart")).andExpect(status().isForbidden());
    }

    private void add(MockHttpSession session, String id, int quantity) throws Exception {
        mvc.perform(post("/api/cart/items").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemId\":\"" + id + "\",\"quantity\":" + quantity + "}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/cart").session(session))
                .andExpect(jsonPath("$.lines[0].lineTotal").isNumber());
    }

    private String review(MockHttpSession session) throws Exception {
        return mvc.perform(post("/api/checkout/review").session(session).with(csrf()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private String confirmation(String quote) {
        return "{\"requestKey\":\"" + JsonPath.read(quote, "$.requestKey")
                + "\",\"quoteVersion\":\"" + JsonPath.read(quote, "$.quoteVersion") + "\"}";
    }

    private int stock() {
        return inventory.findByProductIdentifier(coke.getId()).orElseThrow().getQuantity().getAmount().intValueExact();
    }
}
