package vn.edu.oosd.beverageshop.inventory;

import java.util.List;
import org.salespointframework.catalog.Product.ProductIdentifier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;

/** Repository Spring Data JPA lưu trữ và phân trang lịch sử phiếu nhập kho theo đồ uống. */
public interface StockReceiptRepository extends JpaRepository<StockReceipt, Long> {
    List<StockReceipt> findByBeverageIdOrderByReceivedAtDesc(ProductIdentifier beverageId, Pageable pageable);
}
