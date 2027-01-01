package vn.edu.oosd.beverageshop.catalog;

import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import tools.jackson.core.JacksonException;
import vn.edu.oosd.beverageshop.combo.ComboController;
import vn.edu.oosd.beverageshop.shared.ApiExceptionHandler.ApiError;

/** Bộ xử lý ngoại lệ xác thực dữ liệu cho các API quản lý danh mục đồ uống và combo. */
@Order(0)
@RestControllerAdvice(assignableTypes = {CatalogController.class, ComboController.class})
class CatalogValidationHandler {
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> unreadable(HttpMessageNotReadableException failure) {
        if (failure.getCause() instanceof JacksonException json && !json.getPath().isEmpty()) {
            String field = json.getPath().getLast().getPropertyName();
            if (field != null) return badInput(fieldMessage(field));
        }
        return badInput("Dữ liệu gửi lên không đúng định dạng JSON");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> fields(MethodArgumentNotValidException failure) {
        String message = failure.getBindingResult().getFieldErrors().stream()
                .map(error -> fieldMessage(error.getField())).distinct()
                .collect(java.util.stream.Collectors.joining(", "));
        return badInput(message);
    }

    private ResponseEntity<ApiError> badInput(String message) {
        return ResponseEntity.badRequest().body(new ApiError("INVALID_INPUT", message));
    }

    private String fieldMessage(String path) {
        String field = path.substring(path.lastIndexOf('.') + 1);
        String reason = switch (field) {
            case "name" -> "Tên sản phẩm bắt buộc, tối đa 255 ký tự";
            case "brand" -> "Thương hiệu bắt buộc, tối đa 100 ký tự";
            case "volumeMl" -> "Dung tích phải là số nguyên dương tính bằng ml";
            case "type" -> "Vui lòng chọn loại đồ uống hợp lệ";
            case "packaging" -> "Vui lòng chọn quy cách đóng gói hợp lệ";
            case "price" -> "Giá bán phải lớn hơn 0 VNĐ, tối đa 17 chữ số phần nguyên và 2 chữ số thập phân";
            case "active" -> "Vui lòng chọn trạng thái kinh doanh hợp lệ";
            case "units" -> "Số lượng phải là số nguyên dương trong phạm vi cho phép";
            case "beverageId" -> "Vui lòng chọn đồ uống";
            case "items" -> "Vui lòng chọn thành phần combo";
            default -> "Dữ liệu không hợp lệ";
        };
        return reason + " (" + path + ")";
    }
}
