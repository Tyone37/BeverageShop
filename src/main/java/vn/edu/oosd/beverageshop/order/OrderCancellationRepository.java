package vn.edu.oosd.beverageshop.order;

import org.springframework.data.jpa.repository.JpaRepository;

/** Repository Spring Data JPA quản lý dấu vết hủy đơn {@link OrderCancellation}. */
public interface OrderCancellationRepository extends JpaRepository<OrderCancellation, String> {}
