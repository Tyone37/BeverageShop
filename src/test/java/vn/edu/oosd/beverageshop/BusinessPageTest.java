package vn.edu.oosd.beverageshop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BusinessPageTest {
    @Autowired MockMvc mvc;
    @Autowired UserAccountManagement users;
    MockHttpSession manager, staff;
    String staffName;

    @BeforeEach void setup() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String managerName = "page-manager-" + suffix;
        staffName = "page-staff-" + suffix;
        users.create(managerName, UnencryptedPassword.of("page-password"), Role.of("MANAGER"));
        users.create(staffName, UnencryptedPassword.of("page-password"), Role.of("STAFF"));
        manager = login(managerName); staff = login(staffName);
    }

    @Test void anonymousMustSignInForEveryNewBusinessPage() throws Exception {
        for (String path : List.of("/beverages", "/beverages/new", "/beverages/id/edit", "/combos", "/combos/new",
                "/combos/id/edit", "/inventory", "/sales", "/cart")) {
            mvc.perform(get(path)).andExpect(status().is3xxRedirection());
        }
        mvc.perform(get("/login")).andExpect(status().isOk());
    }

    @Test void staffCanReadAndSellButCannotOpenManagementForms() throws Exception {
        for (String path : List.of("/beverages", "/combos", "/inventory", "/sales")) {
            String html = mvc.perform(get(path).session(staff)).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(html).doesNotContain("href=\"/accounts\"", "href=\"/statistics\"", "id=\"receive-form\"",
                    "href=\"/beverages/new\"", "href=\"/combos/new\"");
        }
        for (String path : List.of("/beverages/new", "/beverages/id/edit", "/combos/new", "/combos/id/edit")) {
            mvc.perform(get(path).session(staff)).andExpect(status().isForbidden()).andExpect(view().name("account/error"));
        }
        mvc.perform(get("/cart").session(staff)).andExpect(redirectedUrl("/sales#cart"));
    }

    @Test void managerPagesRenderSharedNavigationAndUseExistingApiModules() throws Exception {
        for (String path : List.of("/beverages", "/beverages/new", "/beverages/id/edit", "/combos", "/combos/new",
                "/combos/id/edit", "/inventory", "/sales")) {
            String html = mvc.perform(get(path).session(manager)).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(html).contains("href=\"/sales\"", "href=\"/beverages\"", "href=\"/inventory\"",
                    "href=\"/statistics\"", "type=\"module\"");
        }
        mvc.perform(get("/js/shop-api.js").session(manager)).andExpect(status().isOk());
        mvc.perform(get("/js/sales.js").session(staff)).andExpect(status().isOk());
    }

    @Test void lockedStaffCannotUseExistingSessionToOpenBusinessPages() throws Exception {
        var user = users.findByUsername(staffName).orElseThrow();
        user.setEnabled(false); users.save(user);
        for (String path : List.of("/beverages", "/combos", "/inventory", "/sales")) {
            mvc.perform(get(path).session(staff)).andExpect(status().isForbidden());
        }
    }

    private MockHttpSession login(String name) throws Exception {
        return (MockHttpSession) mvc.perform(formLogin().user(name).password("page-password"))
                .andExpect(status().is3xxRedirection()).andReturn().getRequest().getSession(false);
    }
}
