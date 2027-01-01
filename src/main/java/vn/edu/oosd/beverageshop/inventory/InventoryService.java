package vn.edu.oosd.beverageshop.inventory;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.salespointframework.catalog.Product.ProductIdentifier;
import org.salespointframework.inventory.UniqueInventoryItem;
import org.salespointframework.quantity.Quantity;
import org.salespointframework.time.BusinessTime;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.oosd.beverageshop.account.CurrentActor;
import vn.edu.oosd.beverageshop.catalog.Beverage;
import vn.edu.oosd.beverageshop.catalog.BeverageCatalog;
import vn.edu.oosd.beverageshop.shared.BusinessException;

@Service
@Transactional(readOnly = true)
@PreAuthorize("hasAnyRole('MANAGER', 'STAFF')")
public class InventoryService {
    private final BeverageInventory inventory;
    private final BeverageCatalog catalog;
    private final StockReceiptRepository receipts;
    private final CurrentActor actor;
    private final BusinessTime time;
    private final EntityManager entities;

    public InventoryService(BeverageInventory inventory, BeverageCatalog catalog, StockReceiptRepository receipts,
                            CurrentActor actor, BusinessTime time, EntityManager entities) {
        this.inventory = inventory;
        this.catalog = catalog;
        this.receipts = receipts;
        this.actor = actor;
        this.time = time;
        this.entities = entities;
    }

    /** CatalogService gọi trong cùng giao dịch lưu đồ uống mới. Không tạo kho cho combo. */
    @Transactional
    @PreAuthorize("hasRole('MANAGER')")
    public void initialize(Beverage beverage) {
        actor.manager();
        if (inventory.findByProduct(beverage).isEmpty()) {
            inventory.save(new UniqueInventoryItem(beverage, Quantity.of(0)));
        }
    }

    public List<StockView> currentStock() {
        actor.seller();
        return inventory.findAll().stream().map(item -> {
            Beverage beverage = (Beverage) item.getProduct();
            return new StockView(beverage.getId().toString(), beverage.getCode(), beverage.getName(),
                    item.getQuantity().getAmount().intValueExact());
        }).sorted(java.util.Comparator.comparing(StockView::code)).toList();
    }

    @Transactional
    @PreAuthorize("hasRole('MANAGER')")
    public ReceiptView receive(ProductIdentifier beverageId, int quantity) {
        var manager = actor.manager();
        if (quantity <= 0) throw new IllegalArgumentException("Số lượng nhập phải là số nguyên dương");
        Beverage beverage = catalog.findById(beverageId)
                .orElseThrow(() -> new BusinessException("PRODUCT_NOT_FOUND", "Không tìm thấy đồ uống"));
        UniqueInventoryItem item = locked(beverageId);
        Math.addExact(item.getQuantity().getAmount().intValueExact(), quantity);
        item.increaseQuantity(Quantity.of(quantity));
        inventory.save(item);
        StockReceipt receipt = receipts.saveAndFlush(new StockReceipt(beverage, manager, quantity, time.getTime()));
        return toView(receipt);
    }

    @PreAuthorize("hasRole('MANAGER')")
    public List<ReceiptView> receiptHistory(ProductIdentifier beverageId, int page, int size) {
        actor.manager();
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Trang không hợp lệ; kích thước từ 1 đến 100");
        return receipts.findByBeverageIdOrderByReceivedAtDesc(beverageId, PageRequest.of(page, size))
                .stream().map(this::toView).toList();
    }

    public void ensureAvailable(StockDemand demand) {
        actor.seller();
        for (var entry : demand.entries()) {
            UniqueInventoryItem item = inventory.findByProductIdentifier(entry.beverageId())
                    .orElseThrow(() -> missingInventory());
            requireEnough(item, entry);
        }
    }

    /** Mọi khóa giữ tới khi giao dịch chốt đơn commit, không chỉ tới khi phương thức này trả về. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void deduct(StockDemand demand) {
        actor.seller();
        var lockedItems = new ArrayList<UniqueInventoryItem>();
        for (var entry : demand.entries()) {
            UniqueInventoryItem item = locked(entry.beverageId());
            requireEnough(item, entry);
            lockedItems.add(item);
        }
        for (int index = 0; index < lockedItems.size(); index++) {
            UniqueInventoryItem item = lockedItems.get(index);
            item.decreaseQuantity(Quantity.of(demand.entries().get(index).units()));
            inventory.save(item);
        }
    }

    private UniqueInventoryItem locked(ProductIdentifier beverageId) {
        UniqueInventoryItem item = inventory.findForUpdate(beverageId).orElseThrow(() -> missingInventory());
        // Tránh dùng bản sao đã đọc trước khi chờ một giao dịch khác nhả khóa.
        entities.refresh(item, LockModeType.PESSIMISTIC_WRITE);
        return item;
    }

    private void requireEnough(UniqueInventoryItem item, StockDemand.Requirement entry) {
        if (!item.hasSufficientQuantity(Quantity.of(entry.units()))) {
            throw new BusinessException("INSUFFICIENT_STOCK", "Không đủ tồn kho " + entry.code()
                    + ": cần " + entry.units() + ", hiện có " + item.getQuantity().getAmount().toPlainString());
        }
    }

    private BusinessException missingInventory() {
        return new BusinessException("INVENTORY_NOT_INITIALIZED", "Đồ uống chưa được khởi tạo bản ghi tồn kho");
    }

    private ReceiptView toView(StockReceipt receipt) {
        return new ReceiptView(receipt.getReceiptId(), receipt.getBeverage().getId().toString(),
                receipt.getBeverage().getCode(), receipt.getQuantity(), receipt.getManager().getId().toString(),
                receipt.getReceivedAt());
    }

    public record StockView(String beverageId, String code, String name, int quantity) {}
    public record ReceiptView(Long receiptId, String beverageId, String code, int quantity,
                              String managerId, LocalDateTime receivedAt) {}
}
