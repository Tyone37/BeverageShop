package vn.edu.oosd.beverageshop.shared;

/** Ngoại lệ miền mang mã lỗi chuẩn hóa để tầng API và giao diện xử lý tình huống nghiệp vụ. */
public class BusinessException extends RuntimeException {
    private final String code;

    public BusinessException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() { return code; }
}
