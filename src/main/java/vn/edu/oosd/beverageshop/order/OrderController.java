package vn.edu.oosd.beverageshop.order;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.salespointframework.catalog.Product.ProductIdentifier;
import org.salespointframework.order.Cart;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.WebUtils;
import vn.edu.oosd.beverageshop.account.CurrentActor;
import vn.edu.oosd.beverageshop.shared.BusinessException;

/** API cho phần Thymeleaf tích hợp; controller chỉ giữ Cart theo phiên và gọi service. */
@RestController
@RequestMapping("/api")
public class OrderController {
    private static final String SESSION_KEY = OrderController.class.getName() + ".saleSession";
    private final CartService carts;
    private final CheckoutService checkout;
    private final CurrentActor actor;

    public OrderController(CartService carts, CheckoutService checkout, CurrentActor actor) {
        this.carts = carts;
        this.checkout = checkout;
        this.actor = actor;
    }

    @GetMapping("/cart")
    public CartView cart(HttpSession session) {
        SaleSession state = state(session);
        synchronized (state) { return view(carts.summary(cart(state))); }
    }

    @GetMapping("/sale-items")
    public List<QuotedLine> offeredItems(@RequestParam(defaultValue = "") String q) {
        return carts.offeredItems(q);
    }

    @PostMapping("/cart/items")
    public CartView add(@Valid @RequestBody AddItem input, HttpSession session) {
        SaleSession state = state(session);
        synchronized (state) {
            Cart cart = cart(state);
            carts.add(cart, ProductIdentifier.of(input.itemId()), input.quantity());
            return view(carts.summary(cart));
        }
    }

    @PutMapping("/cart/items/{itemId}")
    public CartView update(@PathVariable String itemId, @Valid @RequestBody UpdateQuantity input, HttpSession session) {
        SaleSession state = state(session);
        synchronized (state) {
            Cart cart = cart(state);
            carts.setQuantity(cart, ProductIdentifier.of(itemId), input.quantity());
            return view(carts.summary(cart));
        }
    }

    @DeleteMapping("/cart/items/{itemId}")
    public CartView remove(@PathVariable String itemId, HttpSession session) {
        SaleSession state = state(session);
        synchronized (state) {
            Cart cart = cart(state);
            carts.remove(cart, ProductIdentifier.of(itemId));
            return view(carts.summary(cart));
        }
    }

    @PostMapping("/checkout/review")
    public SaleQuote review(HttpSession session) {
        SaleSession state = state(session);
        synchronized (state) { return checkout.review(cart(state)); }
    }

    @PostMapping("/checkout/confirm")
    public ResponseEntity<?> confirm(@Valid @RequestBody ConfirmSale input, HttpSession session) {
        return finish(input, null, session);
    }

    @PostMapping("/checkout/cancel")
    public ResponseEntity<?> cancel(@Valid @RequestBody CancelSale input, HttpSession session) {
        return finish(new ConfirmSale(input.requestKey(), input.quoteVersion()), input.reason(), session);
    }

    private ResponseEntity<?> finish(ConfirmSale input, String reason, HttpSession session) {
        SaleSession state = state(session);
        synchronized (state) {
            Cart cart = cart(state);
            try {
                var completed = reason == null ? checkout.confirm(cart, input.requestKey(), input.quoteVersion())
                        : checkout.cancel(cart, input.requestKey(), input.quoteVersion(), reason);
                // Proxy service đã commit tại đây. Retry không được xóa giỏ mua mới.
                if (!completed.replayed()) cart.clear();
                return ResponseEntity.ok(completed);
            } catch (BusinessException failure) {
                if (!"QUOTE_CHANGED".equals(failure.getCode()) && !"QUOTE_EXPIRED".equals(failure.getCode())) throw failure;
                // Giao dịch cũ đã rollback; báo giá mới phải được lưu trong giao dịch riêng.
                SaleQuote refreshed = checkout.review(cart);
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(new Requote(failure.getCode(), failure.getMessage(), refreshed));
            }
        }
    }

    private Cart cart(SaleSession state) { return state.forSeller(actor.seller().getId().toString()); }

    private SaleSession state(HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            SaleSession state = (SaleSession) session.getAttribute(SESSION_KEY);
            if (state == null) {
                state = new SaleSession();
                session.setAttribute(SESSION_KEY, state);
            }
            return state;
        }
    }

    private CartView view(CartSummary summary) { return new CartView(summary.lines(), summary.total(), "VND"); }

    public record AddItem(@NotBlank String itemId, @Positive int quantity) {}
    public record UpdateQuantity(@Positive int quantity) {}
    public record ConfirmSale(@NotNull UUID requestKey, @NotNull UUID quoteVersion) {}
    public record CancelSale(@NotNull UUID requestKey, @NotNull UUID quoteVersion,
                             @NotBlank @Size(max = 255) String reason) {}
    public record CartView(List<QuotedLine> lines, BigDecimal total, String currency) {}
    public record Requote(String code, String message, SaleQuote quote) {}
}
