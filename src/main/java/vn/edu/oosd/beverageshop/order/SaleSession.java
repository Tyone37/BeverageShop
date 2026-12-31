package vn.edu.oosd.beverageshop.order;

import org.salespointframework.order.Cart;

/** Controller đồng bộ trên instance này để tránh hai request cùng phiên làm hỏng Cart. */
final class SaleSession {
    private String ownerId;
    private final Cart cart = new Cart();

    Cart forSeller(String sellerId) {
        if (!sellerId.equals(ownerId)) {
            cart.clear();
            ownerId = sellerId;
        }
        return cart;
    }
}
