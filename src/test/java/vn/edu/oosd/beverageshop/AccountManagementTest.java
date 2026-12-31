package vn.edu.oosd.beverageshop;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import jakarta.validation.ConstraintViolationException;
import java.util.UUID;
import org.javamoney.moneta.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.salespointframework.inventory.UniqueInventoryItem;
import org.salespointframework.order.Cart;
import org.salespointframework.order.Order;
import org.salespointframework.order.OrderManagement;
import org.salespointframework.quantity.Quantity;
import org.salespointframework.useraccount.AuthenticationManagement;
import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.oosd.beverageshop.account.*;
import vn.edu.oosd.beverageshop.catalog.*;
import vn.edu.oosd.beverageshop.inventory.BeverageInventory;
import vn.edu.oosd.beverageshop.order.*;
import vn.edu.oosd.beverageshop.shared.BusinessException;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser(username = "accounts-manager", roles = "MANAGER")
class AccountManagementTest {
    @Autowired MockMvc mvc;
    @Autowired AccountService accounts;
    @Autowired UserAccountManagement users;
    @Autowired AuthenticationManagement authentication;
    @Autowired TransactionTemplate transactions;
    @Autowired BeverageCatalog beverages;
    @Autowired BeverageInventory inventory;
    @Autowired CheckoutService checkout;
    @Autowired OrderManagement<Order> orders;
    @Autowired SaleLineSnapshotRepository snapshots;
    String username;
    String staffId;

    @BeforeEach
    void setup() {
        var manager = users.findByUsername("accounts-manager").orElseGet(() -> users.create("accounts-manager",
                UnencryptedPassword.of("test-password"), Role.of("MANAGER")));
        manager.setEnabled(true);
        users.save(manager);
        username = "staff-" + UUID.randomUUID().toString().substring(0, 8);
        staffId = users.create(username, UnencryptedPassword.of("staff-password"), Role.of("STAFF")).getId().toString();
    }

    @Test
    void rendersVietnameseLoginAndAllAccountPagesWithCsrf() throws Exception {
        mvc.perform(get("/login").with(anonymous())).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Đăng nhập")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"_csrf\"")));
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(view().name("account/home"));
        mvc.perform(get("/accounts")).andExpect(status().isOk()).andExpect(view().name("account/list"));
        mvc.perform(get("/accounts/new")).andExpect(status().isOk()).andExpect(view().name("account/create"));
        mvc.perform(get("/accounts/" + staffId + "/edit")).andExpect(status().isOk()).andExpect(view().name("account/edit"));
        mvc.perform(get("/accounts").with(anonymous())).andExpect(status().is3xxRedirection());
    }

    @Test
    void createsOnlyStaffAndAuthenticatesUsingSalespointPassword() throws Exception {
        String newName = username + "new";
        mvc.perform(createRequest(newName).param("roles", "MANAGER").param("enabled", "false"))
                .andExpect(redirectedUrl("/accounts"));
        var saved = users.findByUsername(newName).orElseThrow();
        assertThat(saved.hasRole(Role.of("STAFF"))).isTrue();
        assertThat(saved.hasRole(Role.of("MANAGER"))).isFalse();
        assertThat(saved.isEnabled()).isTrue();
        assertThat(saved.getFirstname()).isEqualTo("Nguyên");
        assertThat(authentication.matches(UnencryptedPassword.of("initial-password"), saved.getPassword())).isTrue();
        mvc.perform(get("/accounts")).andExpect(content().string(org.hamcrest.Matchers.not(
                org.hamcrest.Matchers.containsString("initial-password"))));
        org.springframework.security.test.context.TestSecurityContextHolder.clearContext();
        mvc.perform(formLogin().user(newName).password("initial-password"))
                .andExpect(authenticated().withUsername(newName));
    }

    @Test
    void validatesInputsAndKeepsProfileButNeverRendersSubmittedPassword() throws Exception {
        mvc.perform(post("/accounts").with(csrf()).param("username", "bad name").param("password", "short")
                        .param("firstName", "Nguyên").param("lastName", " ").param("email", "not-email"))
                .andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "username", "password", "lastName", "email"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Nguy&ecirc;n")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("value=\"short\""))));
        assertThat(users.findByUsername("bad name")).isEmpty();
        authenticateManager();
        assertThatExceptionOfType(ConstraintViolationException.class).isThrownBy(() -> accounts.createStaff(
                new StaffForm.Create("bad name", "short", "", "", "bad")));
    }

    @Test
    void rejectsDuplicateUsernameWithoutChangingExistingAccount() throws Exception {
        mvc.perform(createRequest(username)).andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "username"));
        authenticateManager();
        assertThatExceptionOfType(BusinessException.class).isThrownBy(() -> accounts.createStaff(
                new StaffForm.Create(username, "initial-password", "Nguyên", "Hồ Thế", "nguyen@example.com")));
        assertThat(authentication.matches(UnencryptedPassword.of("staff-password"), users.findByUsername(username).orElseThrow().getPassword())).isTrue();
    }

    @Test
    void reportsDuplicateEmailOnCreateAndEditWithoutSaving() throws Exception {
        accounts.updateStaff(staffId, new StaffForm.Profile("Nguyên", "Hồ Thế", username + "@example.com"));
        mvc.perform(post("/accounts").with(csrf()).param("username", username + "new").param("password", "initial-password")
                        .param("firstName", "Nguyên").param("lastName", "Hồ Thế").param("email", username + "@example.com"))
                .andExpect(model().attributeHasFieldErrors("form", "email"));
        assertThat(users.findByUsername(username + "new")).isEmpty();
        String otherId = users.create(username + "other", UnencryptedPassword.of("test-password"), Role.of("STAFF")).getId().toString();
        mvc.perform(post("/accounts/" + otherId + "/edit").with(csrf()).param("firstName", "Khác")
                .param("lastName", "Người").param("email", username + "@example.com"))
                .andExpect(model().attributeHasFieldErrors("form", "email"));
        assertThat(users.findByUsername(username + "other").orElseThrow().getEmail()).isNotEqualTo(username + "@example.com");
    }

    @Test
    void editsProfileWithoutChangingIdentityPasswordRoleOrStatus() throws Exception {
        accounts.setEnabled(staffId, false);
        mvc.perform(post("/accounts/" + staffId + "/edit").with(csrf())
                        .param("firstName", " Nguyên ").param("lastName", " Hồ Thế ").param("email", username + "@example.com")
                        .param("username", "renamed").param("password", "changed-password").param("enabled", "true").param("roles", "MANAGER"))
                .andExpect(redirectedUrl("/accounts"));
        var saved = users.findByUsername(username).orElseThrow();
        assertThat(saved.getId().toString()).isEqualTo(staffId);
        assertThat(saved.getFirstname()).isEqualTo("Nguyên");
        assertThat(saved.getLastname()).isEqualTo("Hồ Thế");
        assertThat(saved.getEmail()).isEqualTo(username + "@example.com");
        assertThat(saved.isEnabled()).isFalse();
        assertThat(saved.hasRole(Role.of("MANAGER"))).isFalse();
        assertThat(authentication.matches(UnencryptedPassword.of("staff-password"), saved.getPassword())).isTrue();
    }

    @Test
    void staffCannotReadOrMutateAccountsThroughHttpOrService() throws Exception {
        for (String path : new String[]{"/accounts", "/accounts/new", "/accounts/" + staffId + "/edit"}) {
            mvc.perform(get(path).with(user(username).roles("STAFF"))).andExpect(status().isForbidden());
        }
        mvc.perform(createRequest(username + "no").with(user(username).roles("STAFF"))).andExpect(status().isForbidden());
        mvc.perform(post("/accounts/" + staffId + "/edit").with(user(username).roles("STAFF")).with(csrf())
                .param("firstName", "N").param("lastName", "H").param("email", "n@example.com")).andExpect(status().isForbidden());
        mvc.perform(post("/accounts/" + staffId + "/status").with(user(username).roles("STAFF")).with(csrf())
                .param("enabled", "false")).andExpect(status().isForbidden());
        var previous = SecurityContextHolder.getContext();
        try {
            authenticateStaff();
            assertThatExceptionOfType(AccessDeniedException.class).isThrownBy(accounts::staffAccounts);
            assertThatExceptionOfType(AccessDeniedException.class).isThrownBy(() -> accounts.setEnabled(staffId, false));
        } finally { SecurityContextHolder.setContext(previous); }
    }

    @Test
    void refusesManagerTargetsAndMissingAccounts() throws Exception {
        String managerId = users.findByUsername("accounts-manager").orElseThrow().getId().toString();
        mvc.perform(post("/accounts/" + managerId + "/status").with(csrf()).param("enabled", "false"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/accounts/" + managerId + "/edit")).andExpect(status().isForbidden());
        mvc.perform(get("/accounts/missing/edit")).andExpect(status().isNotFound());
        assertThat(users.findByUsername("accounts-manager").orElseThrow().isEnabled()).isTrue();
    }

    @Test
    void lockingBlocksNewLoginAndExistingSessionAndUnlockRestoresLogin() throws Exception {
        org.springframework.security.test.context.TestSecurityContextHolder.clearContext();
        var login = mvc.perform(formLogin().user(username).password("staff-password")).andExpect(authenticated()).andReturn();
        var session = (MockHttpSession) login.getRequest().getSession(false);
        mvc.perform(post("/accounts/" + staffId + "/status").with(user("accounts-manager").roles("MANAGER")).with(csrf()).param("enabled", "false"))
                .andExpect(redirectedUrl("/accounts"));
        mvc.perform(formLogin().user(username).password("staff-password")).andExpect(unauthenticated());
        mvc.perform(get("/api/cart").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/").session(session)).andExpect(status().isForbidden());
        mvc.perform(post("/accounts/" + staffId + "/status").with(user("accounts-manager").roles("MANAGER")).with(csrf()).param("enabled", "true"))
                .andExpect(redirectedUrl("/accounts"));
        mvc.perform(formLogin().user(username).password("staff-password")).andExpect(authenticated());
    }

    @Test
    void requiresCsrfAndLogoutInvalidatesSession() throws Exception {
        mvc.perform(post("/accounts/" + staffId + "/status").param("enabled", "false")).andExpect(status().isForbidden());
        assertThat(users.findByUsername(username).orElseThrow().isEnabled()).isTrue();
        var login = mvc.perform(formLogin().user(username).password("staff-password")).andReturn();
        var session = (MockHttpSession) login.getRequest().getSession(false);
        mvc.perform(post("/logout").session(session).with(csrf())).andExpect(redirectedUrl("/login?logout"))
                .andExpect(unauthenticated());
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void preservesCompletedOrderAndSnapshotsAfterEditingAndLockingSeller() {
        var beverage = transactions.execute(status -> {
            var saved = beverages.save(new Beverage("ACC-" + UUID.randomUUID().toString().substring(0, 8), "Nước", Money.of(10000, "VND"),
                    BeverageType.WATER, "Test", 500, PackagingType.BOTTLE));
            inventory.save(new UniqueInventoryItem(saved, Quantity.of(2)));
            return saved;
        });
        String orderId;
        var previous = SecurityContextHolder.getContext();
        try {
            authenticateStaff();
            Cart cart = new Cart(); cart.addOrUpdateItem(beverage, 1);
            var quote = checkout.review(cart);
            orderId = checkout.confirm(cart, quote.requestKey(), quote.quoteVersion()).orderId();
        } finally { SecurityContextHolder.setContext(previous); }
        accounts.updateStaff(staffId, new StaffForm.Profile("Nguyên", "Hồ Thế", username + "@example.com"));
        accounts.setEnabled(staffId, false);
        transactions.executeWithoutResult(status -> {
            var order = orders.get(Order.OrderIdentifier.of(orderId)).orElseThrow();
            assertThat(order.isCompleted()).isTrue();
            assertThat(order.getUserAccountIdentifier().toString()).isEqualTo(staffId);
            assertThat(order.getTotal().isEqualTo(Money.of(10000, "VND"))).isTrue();
        });
        assertThat(snapshots.findByIdOrderId(orderId)).singleElement().satisfies(line ->
                assertThat(line.getUnitPrice()).isEqualByComparingTo("10000"));
    }

    private void authenticateStaff() {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                username, "", java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_STAFF"))));
        SecurityContextHolder.setContext(context);
    }

    private void authenticateManager() {
        SecurityContextHolder.setContext(org.springframework.security.test.context.TestSecurityContextHolder.getContext());
    }

    private MockHttpServletRequestBuilder createRequest(String name) {
        return post("/accounts").with(csrf()).param("username", name).param("password", "initial-password")
                .param("firstName", "Nguyên").param("lastName", "Hồ Thế").param("email", name + "@example.com");
    }
}
