package vn.edu.oosd.beverageshop.order;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repository truy vấn các bản ghi ảnh chụp dòng bán {@link SaleLineSnapshot} theo mã đơn hàng. */
public interface SaleLineSnapshotRepository extends JpaRepository<SaleLineSnapshot, SaleLineSnapshotId> {
    @EntityGraph(attributePaths = "components", type = EntityGraph.EntityGraphType.LOAD)
    List<SaleLineSnapshot> findByIdOrderId(String orderId);
}
