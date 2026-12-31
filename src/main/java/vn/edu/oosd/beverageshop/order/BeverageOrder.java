package vn.edu.oosd.beverageshop.order;

import jakarta.persistence.Entity;
import javax.money.MonetaryAmount;
import org.salespointframework.order.Order;
import org.salespointframework.useraccount.UserAccount.UserAccountIdentifier;
import vn.edu.oosd.beverageshop.shared.Vnd;

/** Salespoint mặc định cộng 0 EUR cho tập phụ phí rỗng; đơn cửa hàng luôn dùng VND. */
@Entity
public class BeverageOrder extends Order {
    protected BeverageOrder() {}

    public BeverageOrder(UserAccountIdentifier seller) { super(seller); }

    @Override
    public MonetaryAmount getTotal() {
        MonetaryAmount total = Vnd.zero();
        for (var line : getOrderLines()) total = total.add(line.getPrice());
        for (var charge : getAllChargeLines()) total = total.add(charge.getPrice());
        return total;
    }
}
