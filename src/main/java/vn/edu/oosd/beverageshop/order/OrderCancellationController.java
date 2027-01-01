package vn.edu.oosd.beverageshop.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

/** Controller REST tiếp nhận yêu cầu hủy đơn hàng ở trạng thái OPEN theo mã đơn. */
@RestController
@RequestMapping("/api/orders")
public class OrderCancellationController {
    private final OrderCancellationService cancellation;

    public OrderCancellationController(OrderCancellationService cancellation) { this.cancellation = cancellation; }

    @PostMapping("/{id}/cancel")
    public CheckoutService.CheckoutResult cancel(@PathVariable String id, @Valid @RequestBody CancelOrder input) {
        return cancellation.cancel(id, input.reason());
    }

    public record CancelOrder(@NotBlank @Size(max = 255) String reason) {}
}
