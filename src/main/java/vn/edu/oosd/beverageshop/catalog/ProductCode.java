package vn.edu.oosd.beverageshop.catalog;

import java.util.Locale;
import vn.edu.oosd.beverageshop.shared.BusinessException;

/** Tiện ích chuẩn hóa, kiểm tra tính bất biến và xử lý trùng mã kinh doanh sản phẩm. */
public final class ProductCode {
    private ProductCode() {}

    public static String normalize(String raw) {
        String code = raw == null ? "" : raw.strip().toUpperCase(Locale.ROOT);
        if (code.isEmpty() || code.length() > 30) {
            throw new BusinessException("INVALID_CODE", "Mã sản phẩm phải có từ 1 đến 30 ký tự");
        }
        return code;
    }

    public static void checkUnchanged(String current, String supplied) {
        if (supplied != null && !normalize(supplied).equalsIgnoreCase(current)) {
            throw new BusinessException("IMMUTABLE_CODE", "Không được đổi mã sản phẩm");
        }
    }

    public static BusinessException duplicate() {
        return new BusinessException("DUPLICATE_CODE", "Mã sản phẩm đã tồn tại");
    }
}
