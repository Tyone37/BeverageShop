# BR-10: hủy đơn OPEN → CANCELED

Triển khai trên nhánh `toan/cancel-order`, phát triển từ `develop` tại `7116a77`. Giữ cấu trúc Thymeleaf MVC + REST JSON + JS modules; luồng bán hiện tại vẫn dùng `CheckoutService`, `SaleQuoteFactory`, `CurrentActor`, snapshot và Salespoint `OrderManagement`.

## Thao tác tại quầy

1. Thêm mặt hàng vào giỏ, chọn **Xem lại và thanh toán**. Review lưu `CheckoutRequest`, chưa tạo đơn hoặc giữ hàng.
2. Chọn **Hủy đơn trước thanh toán**, nhập lý do từ 1–255 ký tự và chọn **Xác nhận hủy đơn**.
3. Máy chủ kiểm tra tài khoản, chủ báo giá, phiên bản, thời hạn và nội dung giỏ. Tạo `BeverageOrder` ở OPEN, thêm OrderLine và snapshot rồi gọi `OrderManagement.cancelOrder()`. Lưu dấu vết và gắn đơn vào mã yêu cầu trong cùng giao dịch.
4. Sau khi commit thành công, controller mới xóa giỏ. Giao diện hiển thị **Đơn hàng đã hủy** và đường dẫn lịch sử; lịch sử có giá/thành phần lúc ghi nhận, lý do, người hủy và thời điểm hủy.

**Quay lại giỏ** chỉ đóng hộp xem lại. Không có chức năng lưu/khôi phục đơn nháp dài hạn. Với đơn OPEN đã được lưu qua hệ thống, biểu mẫu tại `/orders/{id}` cho phép hủy trực tiếp. Không cho phép hủy PAID hoặc COMPLETED; đây không phải luồng hoàn tiền/trả hàng.

## API và tính nhất quán

| API | Request | Điều kiện |
| --- | --- | --- |
| POST `/api/checkout/cancel` | `{requestKey: UUID, quoteVersion: UUID, reason: string}` | Đúng người tạo báo giá; MANAGER cũng không dùng báo giá của người khác |
| POST `/api/orders/{id}/cancel` | `{reason: string}` | STAFF chỉ đơn của mình; MANAGER được hủy mọi OPEN |

Cả hai cần phiên đăng nhập đang hoạt động và CSRF token, trả `{orderId, status: "CANCELED", total, replayed}`. `total` là giá trị đơn bị hủy, không phải doanh thu đã nhận. Danh tính và thời điểm do máy chủ lấy.

- Confirm và cancel khóa cùng hàng `CheckoutRequest`. Hai thao tác tranh chấp chỉ một thao tác thành công; thao tác còn lại nhận `409 ORDER_NOT_CANCELABLE`. Gửi lại cùng thao tác trả cùng đơn với `replayed: true`, không ghi thêm đơn/dấu vết và không xóa giỏ mới.
- Hủy theo ID khóa và đọc lại Order trước khi xét OPEN. Đơn không tồn tại hoặc ngoài phạm vi nhân viên cùng trả `404 ORDER_NOT_FOUND`. PAID/COMPLETED trả `409 ORDER_NOT_CANCELABLE`; gửi lại lệnh hủy CANCELED trả kết quả cũ.
- Lý do trống/quá dài trả 400; sai chủ báo giá/tài khoản khóa trả 403. Sai phiên bản trả `409 INVALID_CHECKOUT`.
- `QUOTE_CHANGED` / `QUOTE_EXPIRED` rollback giao dịch cũ trước khi controller review ở giao dịch riêng. Giao diện giữ ý định hủy, hiển thị báo giá mới, yêu cầu xác nhận lại. Mặt hàng đã ngừng bán phải được cập nhật trong giỏ trước khi lập báo giá hợp lệ.
- Cancel không gọi kiểm tra đủ kho, thanh toán, trừ kho hoặc hoàn tất đơn. Vẫn hủy được giỏ hợp lệ có số lượng vượt tồn. Mọi lỗi lưu đơn/snapshot/dấu vết đều rollback; giỏ giữ nguyên.
- Mất phản hồi hoặc reload giữ thao tác, mã và lý do trong sessionStorage; khóa sửa giỏ và chỉ gửi lại đúng thao tác đang chờ kết quả. Không tự chuyển từ hủy sang thanh toán.
- Kho tự động của Salespoint tiếp tục tắt qua `salespoint.inventory.disable-updates=true`. Báo cáo ngày/tháng tiếp tục chỉ tính COMPLETED.

## Mapping mã nguồn và dữ liệu để cập nhật hồ sơ

| Thành phần | Trách nhiệm |
| --- | --- |
| `OrderController.cancel(CancelSale, HttpSession)` | Hủy tại quầy; quản lý giỏ phiên, re-quote sau rollback |
| `CheckoutService.cancel(Cart, UUID, UUID, String)` | Dùng chung quy trình kiểm tra báo giá với confirm; lưu đơn và snapshot |
| `OrderCancellationController` | REST hủy OPEN theo mã đơn |
| `OrderCancellationService` | Quyền chủ đơn/quản lý, khóa đơn đã lưu, chuyển OPEN → CANCELED và lưu dấu vết |
| `OrderQueryService.Detail` | Thêm `cancellable` và `cancellation` cho giao diện lịch sử |
| `OrderCancellation` / `OrderCancellationRepository` | Bảng `order_cancellation`: `order_id` (PK), `order_ref` (FK duy nhất tới orders), `reason`, `canceled_by`, `canceled_at` |
| `CheckoutRequest.cancel(Order)` | Chỉ liên kết kết quả CANCELED; liên kết order vẫn duy nhất |

Bảng mới được tạo theo cấu hình JPA `ddl-auto=update` hiện có. Không thay đổi trạng thái enum Salespoint, không đổi kiểu UUID của `quoteVersion`, không bỏ các trường snapshot hiện tại. Lý do được lưu trong bảng riêng vì sự kiện hủy của Salespoint không cung cấp trường lý do bền vững trên Order.

TC-08 có thể tạo đơn CANCELED bằng thao tác quầy thật thay cho chỉ seed qua framework; xác minh đơn hiện trong lịch sử, có snapshot/lý do và bị loại khỏi báo cáo ngày/tháng. Sơ đồ trạng thái giữ OPEN → CANCELED; sequence hủy cần phản ánh giao dịch nguyên tử và xóa giỏ sau commit. Word/PDF và 19 sơ đồ UML gốc chưa được chỉnh trong thay đổi này; bảng trên là căn cứ đồng bộ theo code đã chốt.

## Kiểm thử

`CheckoutServiceTest` kiểm tra snapshot, dấu vết, không thanh toán/giảm kho, replay, rollback và tranh chấp confirm/cancel. `SalesApiTest` kiểm tra HTTP, CSRF, quyền, giỏ sau commit/replay, lịch sử và loại đơn hủy khỏi báo cáo. `BusinessUiBrowserTest` thao tác hủy combo, lý do bắt buộc, lịch sử và khôi phục sau đổi báo giá/mất phản hồi/reload bằng Chrome với API thật.

```powershell
mvn -B -ntp clean verify
```

Kết quả JUnit: `target/surefire-reports`; ảnh trình duyệt: `target/business-screenshots`. Các phép thử dùng H2 riêng, không thay thế kiểm tra trên MySQL của nhóm.

Đã chạy `mvn -B -ntp clean verify` bằng JDK 25.0.4, Maven 3.9.16: **106 ca đạt, 0 thất bại, 0 lỗi, 0 bỏ qua; BUILD SUCCESS**, gồm 15 ca bổ sung (8 service, 4 API, 3 trình duyệt). Các ca mới bao gồm rollback khi lưu dấu vết thất bại, báo giá hết hạn, tranh chấp confirm/cancel, gửi trùng hủy tại quầy và hủy theo ID. JavaScript đã qua kiểm tra cú pháp bằng Node.

Sau chỉnh sửa thông báo nhập lý do và nhãn thời điểm tạo đơn, đã chạy lại `mvn -B -ntp package -Dtest=BusinessUiBrowserTest`: **11/11 ca đạt**, đóng gói JAR thành công.
