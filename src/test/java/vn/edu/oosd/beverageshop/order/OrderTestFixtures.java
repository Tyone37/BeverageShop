package vn.edu.oosd.beverageshop.order;

import java.util.List;
import org.salespointframework.order.Order;
import org.salespointframework.order.OrderManagement;
import org.salespointframework.quantity.Quantity;
import org.salespointframework.useraccount.UserAccount;
import vn.edu.oosd.beverageshop.catalog.Beverage;
import vn.edu.oosd.beverageshop.shared.Vnd;

/** Đơn OPEN đã lưu có đầy đủ lịch sử, chỉ dùng để kiểm tra đường hủy theo ID. */
public final class OrderTestFixtures {
    private OrderTestFixtures() {}

    public static String open(OrderManagement<Order> orders, SaleLineSnapshotRepository snapshots,
                              UserAccount seller, Beverage beverage) {
        Order order = new BeverageOrder(seller.getId());
        order.addOrderLine(beverage, Quantity.of(1));
        order = orders.save(order);
        var line = new QuotedLine(beverage.getId().toString(), beverage.getName(), Vnd.amount(beverage.getPrice()), 1, List.of());
        snapshots.saveAndFlush(new SaleLineSnapshot(order, beverage, order.getOrderLines().stream().findFirst().orElseThrow(), line));
        return order.getId().toString();
    }
}
