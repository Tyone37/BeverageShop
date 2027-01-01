package vn.edu.oosd.beverageshop;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import java.util.UUID;
import org.javamoney.moneta.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.salespointframework.inventory.UniqueInventoryItem;
import org.salespointframework.quantity.Quantity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.oosd.beverageshop.catalog.*;
import vn.edu.oosd.beverageshop.inventory.*;

@SpringBootTest
@ActiveProfiles("test")
@WithMockUser(username = "inventory-manager", roles = "MANAGER")
class InventoryServiceTest {
    @Autowired InventoryService service;
    @Autowired BeverageCatalog catalog;
    @Autowired BeverageInventory inventory;
    @Autowired UserAccountManagement users;
    @Autowired TransactionTemplate transactions;
    @MockitoSpyBean StockReceiptRepository receipts;
    Beverage beverage;

    @BeforeEach
    void setup() {
        if (users.findByUsername("inventory-manager").isEmpty()) {
            users.create("inventory-manager", UnencryptedPassword.of("test-password"), Role.of("MANAGER"));
        }
        beverage = transactions.execute(status -> {
            Beverage saved = catalog.save(new Beverage("INV-" + UUID.randomUUID().toString().substring(0, 8),
                    "Nước thử", Money.of(10000, "VND"), BeverageType.WATER, "Test", 500, PackagingType.BOTTLE));
            inventory.save(new UniqueInventoryItem(saved, Quantity.of(0)));
            return saved;
        });
    }

    @Test
    void initializesOneEmptyInventoryRecordForEachBeverage() {
        service.initialize(beverage);
        assertThat(inventory.findByProductIdentifier(beverage.getId())).isPresent();
        assertThat(stock()).isZero();
    }

    @Test
    void receivesStockAndRecordsAuthenticatedManager() {
        var receipt = service.receive(beverage.getId(), 20);
        assertThat(receipt.quantity()).isEqualTo(20);
        assertThat(receipt.managerId()).isEqualTo(users.findByUsername("inventory-manager").orElseThrow().getId().toString());
        assertThat(stock()).isEqualTo(20);
        assertThat(service.receiptHistory(beverage.getId(), 0, 10)).hasSize(1);
    }

    @Test
    void rejectsNonPositiveQuantityWithoutWriting() {
        assertThatIllegalArgumentException().isThrownBy(() -> service.receive(beverage.getId(), 0));
        assertThatIllegalArgumentException().isThrownBy(() -> service.receive(beverage.getId(), -1));
        assertThat(stock()).isZero();
        assertThat(service.receiptHistory(beverage.getId(), 0, 10)).isEmpty();
    }

    @Test
    void rollsBackStockWhenReceiptCannotBeSaved() {
        doThrow(new IllegalStateException("Lỗi lưu phiếu giả lập")).when(receipts).saveAndFlush(any());
        assertThatIllegalStateException().isThrownBy(() -> service.receive(beverage.getId(), 10));
        assertThat(stock()).isZero();
        assertThat(service.receiptHistory(beverage.getId(), 0, 10)).isEmpty();
    }

    @Test
    @WithMockUser(username = "inventory-manager", roles = "STAFF")
    void staffCannotReceiveStockEvenWhenCallingServiceDirectly() {
        assertThatExceptionOfType(AccessDeniedException.class).isThrownBy(() -> service.receive(beverage.getId(), 10));
    }

    private int stock() {
        return inventory.findByProductIdentifier(beverage.getId()).orElseThrow().getQuantity().getAmount().intValueExact();
    }
}
