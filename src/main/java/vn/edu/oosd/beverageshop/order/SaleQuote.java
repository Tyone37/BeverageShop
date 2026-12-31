package vn.edu.oosd.beverageshop.order;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record SaleQuote(UUID requestKey, UUID quoteVersion, List<QuotedLine> lines,
                        BigDecimal total, LocalDateTime expiresAt) {
    public SaleQuote { lines = List.copyOf(lines); }
}
