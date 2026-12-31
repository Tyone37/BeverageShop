package vn.edu.oosd.beverageshop.shared;

import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Bộ xử lý ngoại lệ tập trung chuyển đổi lỗi nghiệp vụ và dữ liệu thành mã HTTP cùng phản hồi JSON thống nhất. */
@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiError> business(BusinessException failure) {
        HttpStatus status = switch (failure.getCode()) {
            case "PRODUCT_NOT_FOUND", "CART_ITEM_NOT_FOUND", "ORDER_NOT_FOUND" -> HttpStatus.NOT_FOUND;
            default -> HttpStatus.CONFLICT;
        };
        return ResponseEntity.status(status).body(new ApiError(failure.getCode(), failure.getMessage()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> denied(AccessDeniedException failure) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiError("ACCESS_DENIED", "Tài khoản không có quyền thực hiện thao tác này"));
    }

    @ExceptionHandler({IllegalArgumentException.class, ArithmeticException.class, ConstraintViolationException.class,
            HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiError> invalid(Exception failure) {
        return ResponseEntity.badRequest().body(new ApiError("INVALID_INPUT", "Dữ liệu không hợp lệ; số lượng phải là số nguyên dương trong phạm vi cho phép"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> fields(MethodArgumentNotValidException failure) {
        String message = failure.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(java.util.stream.Collectors.joining(", "));
        return ResponseEntity.badRequest().body(new ApiError("INVALID_INPUT", message));
    }

    @ExceptionHandler(org.springframework.dao.OptimisticLockingFailureException.class)
    public ResponseEntity<ApiError> stale(RuntimeException failure) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError("CONCURRENT_UPDATE", "Dữ liệu đã thay đổi, vui lòng tải lại"));
    }

    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<ApiError> busy(PessimisticLockingFailureException failure) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError("CONCURRENT_UPDATE", "Dữ liệu đang được cập nhật; vui lòng thử lại"));
    }

    @ExceptionHandler({DataAccessException.class, IllegalStateException.class})
    public ResponseEntity<ApiError> persistence(RuntimeException failure) {
        LOG.error("Không thể hoàn tất giao dịch bán hàng hoặc nhập kho", failure);
        return ResponseEntity.internalServerError().body(new ApiError("TRANSACTION_FAILED", "Không thể lưu giao dịch; vui lòng thử lại"));
    }

    public record ApiError(String code, String message) {}
}
