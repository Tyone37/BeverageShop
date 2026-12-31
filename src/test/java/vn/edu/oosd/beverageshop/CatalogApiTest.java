package vn.edu.oosd.beverageshop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.oosd.beverageshop.catalog.BeverageCatalog;
import vn.edu.oosd.beverageshop.inventory.BeverageInventory;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser(username = "catalog-manager", roles = "MANAGER")
class CatalogApiTest {
    @Autowired MockMvc mvc;
    @Autowired BeverageCatalog beverages;
    @Autowired BeverageInventory inventory;
    @Autowired UserAccountManagement users;

    final String code = "TEA-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    final String body = """
            {"code":"%s","name":"Trà xanh","type":"TEA","brand":"Sen","volumeMl":330,
             "packaging":"CAN","price":12000,"active":true}
            """.formatted(code);

    @BeforeEach
    void setup() {
        users.findByUsername("catalog-manager").orElseGet(() -> users.create("catalog-manager",
                UnencryptedPassword.of("test-password"), Role.of("MANAGER")));
        users.findByUsername("catalog-staff").orElseGet(() -> users.create("catalog-staff",
                UnencryptedPassword.of("test-password"), Role.of("STAFF")));
    }

    String create() throws Exception {
        String result = mvc.perform(post("/api/beverages").with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(result, "$.itemId");
    }

    @Test
    void createsStockOnceAndPreservesIdentityAcrossEdits() throws Exception {
        String id = create();
        var beverage = beverages.findByCode(code).orElseThrow();
        var stock = inventory.findByProduct(beverage).orElseThrow();
        assertThat(stock.getQuantity().getAmount()).isZero();
        mvc.perform(put("/api/beverages/{id}", id).with(csrf()).contentType("application/json")
                        .content(body.replace("12000","15000").replace("330","500").replace("Trà xanh","Trà sen")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/beverages/{id}", id).with(user("catalog-staff").roles("STAFF")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.price").value(15000))
                .andExpect(jsonPath("$.name").value("Trà sen")).andExpect(jsonPath("$.volumeMl").value(500));
        for (boolean active : new boolean[]{false, true}) {
            mvc.perform(patch("/api/beverages/{id}/active", id).with(csrf()).contentType("application/json")
                            .content("{\"active\":" + active + "}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(active));
        }
        assertThat(inventory.findByProduct(beverage).orElseThrow().getId()).isEqualTo(stock.getId());
    }

    @Test
    void rejectsDuplicateAndChangingCode() throws Exception {
        String id = create();
        mvc.perform(post("/api/beverages").with(csrf()).contentType("application/json")
                        .content(body.replace(code, " " + code.toLowerCase() + " ")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_CODE"));
        mvc.perform(put("/api/beverages/{id}", id).with(csrf()).contentType("application/json")
                        .content(body.replace(code, "NEW")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IMMUTABLE_CODE"));
    }

    @Test
    void rejectsInvalidFieldsAndUnauthorizedWrites() throws Exception {
        mvc.perform(post("/api/beverages").with(csrf()).contentType("application/json")
                        .content(body.replace("330","0").replace("12000","-1").replace("Sen"," ")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message",
                        org.hamcrest.Matchers.containsString("volumeMl")));
        mvc.perform(post("/api/beverages").with(csrf()).with(user("catalog-staff").roles("STAFF"))
                        .contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/api/beverages").contentType("application/json").content(body))
                .andExpect(status().isForbidden());
        assertThat(beverages.findByCode(code)).isEmpty();
    }

    String comboForm(String beverageId) {
        return """
                {"code":"CB-%s","name":"Cặp trà","price":21000,"active":true,
                 "items":[{"beverageId":"%s","units":2}]}
                """.formatted(code, beverageId);
    }

    String createCombo(String input) throws Exception {
        String result = mvc.perform(post("/api/combos").with(csrf()).contentType("application/json").content(input))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.available").value(true))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(result, "$.itemId");
    }

    void active(String path, boolean value) throws Exception {
        mvc.perform(patch(path + "/active").with(csrf()).contentType("application/json")
                .content("{\"active\":" + value + "}")).andExpect(status().isOk());
    }

    @Test
    void updatesComboAndFollowsBeverageStatusAtPointOfSale() throws Exception {
        String id = create();
        String form = comboForm(id);
        String combo = createCombo(form);
        mvc.perform(put("/api/combos/{id}", combo).with(csrf()).contentType("application/json")
                        .content(form.replace(":2}",":3}").replace("21000","30000")))
                .andExpect(status().isOk());
        active("/api/beverages/" + id, false);
        mvc.perform(get("/api/combos/{id}", combo)).andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.price").value(30000)).andExpect(jsonPath("$.items[0].units").value(3));
        mvc.perform(post("/api/cart/items").with(csrf()).contentType("application/json")
                        .content("{\"itemId\":\"" + combo + "\",\"quantity\":1}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PRODUCT_INACTIVE"));
        active("/api/combos/" + combo, false);
        active("/api/beverages/" + id, true);
        active("/api/combos/" + combo, true);
        mvc.perform(get("/api/combos/{id}", combo)).andExpect(jsonPath("$.available").value(true));
    }

    @Test
    void validatesComponentsAndPermissions() throws Exception {
        String id = create();
        String form = comboForm(id);
        mvc.perform(post("/api/combos").with(csrf()).with(user("catalog-staff").roles("STAFF"))
                        .contentType("application/json").content(form)).andExpect(status().isForbidden());
        mvc.perform(post("/api/combos").with(csrf()).contentType("application/json").content(form.replace(":2}",":1}")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_UNITS"));
        mvc.perform(post("/api/combos").with(csrf()).contentType("application/json").content(form.replace(":2}",":0}")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/combos").with(csrf()).contentType("application/json")
                        .content(form.replace("}]", "},{\"beverageId\":\"" + id + "\",\"units\":1}]")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_COMPONENT"));
        active("/api/beverages/" + id, false);
        mvc.perform(post("/api/combos").with(csrf()).contentType("application/json").content(form))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PRODUCT_INACTIVE"));
    }

    @Test
    void sharesBusinessCodesAcrossProductTypes() throws Exception {
        String form = comboForm(create());
        mvc.perform(post("/api/combos").with(csrf()).contentType("application/json").content(form.replace("CB-", "")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_CODE"));
        createCombo(form);
        mvc.perform(post("/api/beverages").with(csrf()).contentType("application/json")
                        .content(body.replace(code, "CB-" + code)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_CODE"));
    }

    @Test
    void staffFindsByPartialNameAndCodeWithFullDetails() throws Exception {
        String id = create();
        String combo = createCombo(comboForm(id));
        var staff = user("catalog-staff").roles("STAFF");
        mvc.perform(get("/api/beverages").with(staff).param("q","  " + code.substring(2).toLowerCase() + " "))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].itemId").value(id))
                .andExpect(jsonPath("$[0].volumeMl").value(330)).andExpect(jsonPath("$[0].packaging").value("CAN"));
        mvc.perform(get("/api/beverages").with(staff).param("q","RÀ X"))
                .andExpect(jsonPath("$[?(@.itemId == '%s')]".formatted(id)).isNotEmpty());
        mvc.perform(get("/api/combos").with(staff).param("q","cẶp"))
                .andExpect(jsonPath("$[?(@.itemId == '%s')]".formatted(combo)).isNotEmpty());
        mvc.perform(get("/api/sale-items").with(staff).param("q",code.toLowerCase()))
                .andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/api/sale-items").with(staff).param("q","CB-" + code))
                .andExpect(jsonPath("$[0].itemId").value(combo))
                .andExpect(jsonPath("$[0].productName").value("Cặp trà"));
    }

    @Test
    void inactiveProductsRemainSearchableButCannotBeOffered() throws Exception {
        String id = create();
        createCombo(comboForm(id));
        active("/api/beverages/" + id, false);
        mvc.perform(get("/api/beverages").param("q",code)).andExpect(jsonPath("$[0].active").value(false));
        mvc.perform(get("/api/combos").param("q",code)).andExpect(jsonPath("$[0].available").value(false));
        mvc.perform(get("/api/sale-items").param("q",code)).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/beverages").param("q","%")).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/combos").param("q","   ")).andExpect(jsonPath("$").isNotEmpty());
    }

    @Test
    void rejectsNumericEnumsOnCreateAndEditWithoutSaving() throws Exception {
        String id = create();
        for (String ordinal : java.util.List.of("0", "1", "\"0\"")) {
            String badType = body.replace("\"TEA\"", ordinal);
            String badPackage = body.replace("\"CAN\"", ordinal);
            for (String input : java.util.List.of(badType, badPackage)) {
                String message = input.equals(badType) ? "loại đồ uống" : "quy cách đóng gói";
                mvc.perform(post("/api/beverages").with(csrf()).contentType("application/json")
                                .content(input.replace(code, code + "-BAD")))
                        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                        .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString(message)));
                mvc.perform(put("/api/beverages/{id}", id).with(csrf()).contentType("application/json")
                                .content(input.replace("12000", "15000")))
                        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message",
                                org.hamcrest.Matchers.containsString(message)));
            }
        }
        assertThat(beverages.findByCode(code + "-BAD")).isEmpty();
        mvc.perform(get("/api/beverages/{id}", id)).andExpect(jsonPath("$.price").value(12000))
                .andExpect(jsonPath("$.type").value("TEA")).andExpect(jsonPath("$.packaging").value("CAN"));
    }

    @Test
    void explainsBadFieldsInVietnamese() throws Exception {
        var cases = java.util.Map.of(
                body.replace("330", "330.5"), "Dung tích",
                body.replace("CAN", "BAD"), "quy cách đóng gói",
                body.replace("12000", "\"abc\""), "Giá bán",
                body.replace("12000", "0"), "Giá bán",
                body.replace("Sen", " "), "Thương hiệu");
        for (var bad : cases.entrySet()) {
            mvc.perform(post("/api/beverages").with(csrf()).contentType("application/json").content(bad.getKey()))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message",
                            org.hamcrest.Matchers.containsString(bad.getValue())));
        }
        assertThat(beverages.findByCode(code)).isEmpty();
        mvc.perform(post("/api/combos").with(csrf()).contentType("application/json")
                        .content(comboForm(create()).replace(":2}",":1.5}")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message",
                        org.hamcrest.Matchers.containsString("Số lượng")));
    }

    @Test
    void keepsComboLookupCodeAcrossEditsAndSearches() throws Exception {
        String form = comboForm(create());
        String id = createCombo(form);
        String lookup = "CB-" + code;
        mvc.perform(put("/api/combos/{id}", id).with(csrf()).contentType("application/json")
                        .content(form.replace("21000","25000")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(lookup));
        mvc.perform(get("/api/combos/{id}", id)).andExpect(jsonPath("$.code").value(lookup));
        for (String path : java.util.List.of("/api/combos", "/api/sale-items")) {
            mvc.perform(get(path).param("q", lookup.toLowerCase()))
                    .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].itemId").value(id));
        }
    }

    @Test
    void priceChangeRequiresManagerAndLeavesOtherFieldsAlone() throws Exception {
        String id = create();
        String path = "/api/beverages/" + id + "/price";
        mvc.perform(patch(path).with(csrf()).with(user("catalog-staff").roles("STAFF"))
                        .contentType("application/json").content("{\"price\":18000}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch(path).with(csrf()).contentType("application/json").content("{\"price\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString("Giá bán")));
        mvc.perform(get("/api/beverages/{id}", id)).andExpect(jsonPath("$.price").value(12000));
        mvc.perform(patch(path).with(csrf()).contentType("application/json").content("{\"price\":18000}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/beverages/{id}", id)).andExpect(jsonPath("$.price").value(18000))
                .andExpect(jsonPath("$.active").value(true)).andExpect(jsonPath("$.code").value(code));
    }

    @Test
    void comboCountsUnitsAndRejectsDuplicateComponentsWithoutChangingComposition() throws Exception {
        create();
        var tea = beverages.findByCode(code).orElseThrow();
        var other = new vn.edu.oosd.beverageshop.catalog.Beverage(code + "-B", "Trà chai", tea.getPrice(),
                tea.getType(), tea.getBrand(), 500, vn.edu.oosd.beverageshop.catalog.PackagingType.BOTTLE);
        var line = new vn.edu.oosd.beverageshop.combo.ComboItem(tea, 2);
        var combo = new vn.edu.oosd.beverageshop.combo.Combo("Bộ trà", tea.getPrice(), java.util.List.of(line));
        combo.addItem(other, 1);
        combo.validate();
        assertThat(line.requiredUnits(3)).isEqualTo(6);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> combo.addItem(tea, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(combo.totalUnits()).isEqualTo(3);
    }
}
