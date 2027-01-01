package vn.edu.oosd.beverageshop.inventory;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.salespointframework.catalog.Product.ProductIdentifier;
import org.salespointframework.inventory.UniqueInventory;
import org.salespointframework.inventory.UniqueInventoryItem;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Kho tồn kho mở rộng {@link org.salespointframework.inventory.UniqueInventory} với truy vấn khóa bi quan {@code PESSIMISTIC_WRITE}. */
public interface BeverageInventory extends UniqueInventory<UniqueInventoryItem> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from UniqueInventoryItem i where i.product.id = :productId")
    Optional<UniqueInventoryItem> findForUpdate(ProductIdentifier productId);
}
