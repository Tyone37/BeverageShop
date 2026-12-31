package vn.edu.oosd.beverageshop.shared;

import java.math.BigDecimal;
import javax.money.MonetaryAmount;
import org.javamoney.moneta.Money;

/** Tiện ích chuẩn hóa, kiểm tra số tiền dương và trích xuất giá trị {@link java.math.BigDecimal} theo đơn vị VND. */
public final class Vnd {
    private Vnd() {}

    public static MonetaryAmount zero() { return Money.of(0, "VND"); }

    public static BigDecimal amount(MonetaryAmount money) {
        if (money == null || !"VND".equals(money.getCurrency().getCurrencyCode())) {
            throw new IllegalArgumentException("Giá tiền phải sử dụng VND");
        }
        return money.getNumber().numberValueExact(BigDecimal.class).stripTrailingZeros();
    }

    public static MonetaryAmount positive(MonetaryAmount money) {
        BigDecimal value = amount(money);
        if (value.signum() <= 0 || value.scale() > 2 || value.precision() - value.scale() > 17) {
            throw new IllegalArgumentException("Giá bán phải lớn hơn 0 và nằm trong DECIMAL(19,2)");
        }
        return money;
    }
}
