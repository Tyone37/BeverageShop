package vn.edu.oosd.beverageshop.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.salespointframework.catalog.Product.ProductIdentifier;
import org.springframework.web.bind.annotation.*;

/** Controller REST cung cấp API xem tồn kho hiện tại, nhập hàng và tra cứu lịch sử phiếu nhập. */
@RestController
@RequestMapping("/api/inventory")
public class InventoryController {
    private final InventoryService inventory;

    public InventoryController(InventoryService inventory) { this.inventory = inventory; }

    @GetMapping
    public List<InventoryService.StockView> stock() { return inventory.currentStock(); }

    @PostMapping("/receipts")
    public InventoryService.ReceiptView receive(@Valid @RequestBody ReceiveStock input) {
        return inventory.receive(ProductIdentifier.of(input.beverageId()), input.quantity());
    }

    @GetMapping("/receipts")
    public List<InventoryService.ReceiptView> history(@RequestParam String beverageId,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return inventory.receiptHistory(ProductIdentifier.of(beverageId), page, size);
    }

    public record ReceiveStock(@NotBlank String beverageId, @Positive int quantity) {}
}
