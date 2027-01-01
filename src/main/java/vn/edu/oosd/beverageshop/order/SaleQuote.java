package vn.edu.oosd.beverageshop.order;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** DTO báo giá trả về khi xem lại giỏ hàng, chứa khóa xác nhận, phiên bản báo giá, tổng tiền và thời hạn hiệu lực. */
public record SaleQuote(UUID requestKey, UUID quoteVersion, List<QuotedLine> lines,
                        BigDecimal total, LocalDateTime expiresAt) {
    public SaleQuote { lines = List.copyOf(lines); }
}
