package vn.edu.oosd.beverageshop.order;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Repository khóa và lưu {@link CheckoutRequest} nhằm chống gửi trùng xác nhận hoặc hủy đơn. */
public interface CheckoutRequestRepository extends JpaRepository<CheckoutRequest, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from CheckoutRequest r where r.requestKey = :requestKey")
    Optional<CheckoutRequest> findForUpdate(UUID requestKey);
}
