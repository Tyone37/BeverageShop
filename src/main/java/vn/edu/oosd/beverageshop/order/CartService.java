package vn.edu.oosd.beverageshop.order;

import java.util.List;
import org.salespointframework.catalog.Product.ProductIdentifier;
import org.salespointframework.order.Cart;
import org.salespointframework.order.CartItem;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.oosd.beverageshop.account.CurrentActor;
import vn.edu.oosd.beverageshop.shared.BusinessException;

/** Dịch vụ quản lý giỏ hàng theo phiên (thêm, sửa số lượng, xóa dòng và lập bảng tóm tắt giá phía máy chủ). */
@Service
@Transactional(readOnly = true)
@PreAuthorize("hasAnyRole('MANAGER', 'STAFF')")
public class CartService {
    private final CurrentActor actor;
    private final SaleQuoteFactory quotes;

    public CartService(CurrentActor actor, SaleQuoteFactory quotes) {
        this.actor = actor;
        this.quotes = quotes;
    }

    public void add(Cart cart, ProductIdentifier id, int quantity) {
        actor.seller();
        requirePositive(quantity);
        int current = cart.getQuantity(id).getAmount().intValueExact();
        replace(cart, id, Math.addExact(current, quantity));
    }

    public void setQuantity(Cart cart, ProductIdentifier id, int quantity) {
        actor.seller();
        requirePositive(quantity);
        requiredItem(cart, id);
        replace(cart, id, quantity);
    }

    public void remove(Cart cart, ProductIdentifier id) {
        actor.seller();
        cart.removeItem(requiredItem(cart, id).getId());
    }

    public CartSummary summary(Cart cart) {
        actor.seller();
        return quotes.summarize(cart);
    }

    public List<QuotedLine> offeredItems(String query) {
        actor.seller();
        return quotes.offeredItems(query);
    }

    private void replace(Cart cart, ProductIdentifier id, int quantity) {
        var product = quotes.current(id);
        // Kiểm tra toàn bộ định lượng trước khi sửa Cart thật, kể cả phép nhân/cộng dồn combo bị tràn int.
        Cart candidate = new Cart();
        for (var item : cart) {
            if (!item.getProduct().getId().equals(id)) candidate.addOrUpdateItem(item.getProduct(), item.getQuantity());
        }
        candidate.addOrUpdateItem(product, quantity);
        quotes.summarize(candidate);
        // Cart.addOrUpdateItem giữ tham chiếu Product cũ khi cộng dồn; thay dòng để cập nhật giá hiện tại.
        cart.stream().filter(item -> item.getProduct().getId().equals(id)).findFirst()
                .ifPresent(item -> cart.removeItem(item.getId()));
        cart.addOrUpdateItem(product, quantity);
    }

    private CartItem requiredItem(Cart cart, ProductIdentifier id) {
        return cart.stream().filter(item -> item.getProduct().getId().equals(id)).findFirst()
                .orElseThrow(() -> new BusinessException("CART_ITEM_NOT_FOUND", "Mặt hàng không có trong giỏ"));
    }

    private void requirePositive(int quantity) {
        if (quantity <= 0) throw new IllegalArgumentException("Số lượng phải là số nguyên dương; dùng thao tác xóa để bỏ món");
    }
}
