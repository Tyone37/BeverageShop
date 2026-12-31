# API danh mục đồ uống và combo

Giao diện dùng các API này có tại `/beverages` và `/combos`, gồm tìm kiếm, chi tiết đồ uống, biểu mẫu thêm/sửa và ngừng/mở lại kinh doanh theo quyền. Xem [mapping giao diện nghiệp vụ](giao-dien-nghiep-vu.md).

## Xem và tìm kiếm (FR-03)

MANAGER và STAFF dùng tham số `q` để tìm một phần tên hoặc mã, không phân biệt chữ hoa/thường. Bỏ trống để liệt kê. Kết quả là mảng JSON, không có kết quả trả `[]`.

| Ví dụ | Nội dung |
| --- | --- |
| GET /api/beverages?q=coca | Đồ uống kèm thông tin chi tiết, bao gồm cả sản phẩm ngừng bán |
| GET /api/combos?q=demo | Combo kèm định lượng và trạng thái từng thành phần |
| GET /api/sale-items?q=demo | Quầy bán hàng, gồm cả hai loại, loại bỏ mặt hàng ngừng bán và combo có thành phần ngừng bán |

Thử với profile demo mới và từ khóa `demo`. Hai đồ uống cùng một combo xuất hiện ở quầy. Dùng `itemId` trong kết quả để thêm vào giỏ. Cấu trúc phản hồi của quầy giữ nguyên theo tài liệu API bán hàng.

## Quản lý đồ uống (FR-04, UC-06)

Dùng phiên đăng nhập và CSRF như [API bán hàng](api-kho-ban-hang.md). Mọi thao tác ghi yêu cầu MANAGER. STAFF và MANAGER đều xem được chi tiết. Gửi JSON với Content-Type application/json.

| Phương thức | Đường dẫn | Kết quả |
| --- | --- | --- |
| POST | /api/beverages | 201, trả đồ uống và tạo kho 0 trong cùng giao dịch |
| GET | /api/beverages/{id} | Chi tiết đồ uống |
| PUT | /api/beverages/{id} | Thay toàn bộ thông tin, có thể bỏ code |
| PATCH | /api/beverages/{id}/price | Chỉ đổi giá đồ uống, gửi `{"price":18000}` |
| PATCH | /api/beverages/{id}/active | Gửi `{"active":false}` để ngừng bán, true để mở lại |

Ví dụ tạo đồ uống

```json
{"code":"TEA-330","name":"Trà xanh","type":"TEA","brand":"Sen","volumeMl":330,
 "packaging":"CAN","price":12000,"active":true}
```

Kết quả có thêm `itemId` do Salespoint sinh, dùng làm `{id}` và để thêm vào giỏ. Mã nghiệp vụ `code` được bỏ khoảng trắng hai đầu, viết hoa, tối đa 30 ký tự và giữ nguyên sau khi tạo. Giá VND dương theo DECIMAL(19,2). Dung tích là số nguyên dương. Tên tối đa 255 ký tự, thương hiệu tối đa 100 ký tự.

- type nhận SOFT_DRINK, WATER, JUICE, TEA, COFFEE, MILK, OTHER.
- packaging nhận CAN, BOTTLE, CARTON, CUP, OTHER.
- Khi gặp 400 (sai trường), 403 (quyền/CSRF), 404 (không tìm thấy) hoặc 409 (mã trùng, đổi mã, xung đột), giao diện giữ biểu mẫu và hiển thị message nếu có. Chỉ xóa dữ liệu nhập sau khi lưu thành công.
- Không xóa vật lý. Ngừng bán đồ uống sẽ chặn bán cả combo chứa đồ uống đó. Chỉnh sửa không khởi tạo lại kho.

## Combo (EX-01, BR-16, BR-17)

Các phương thức POST, GET, PUT và PATCH trạng thái có quyền tương tự bảng trên, thay `/api/beverages` bằng `/api/combos`. Đổi giá combo bằng PUT. Mã tra cứu combo không được trùng mã đồ uống. Combo không có bản ghi kho riêng.

```json
{"code":"CB-TRA","name":"Cặp trà","price":21000,"active":true,
 "items":[{"beverageId":"<itemId của TEA-330>","units":2}]}
```

POST và PUT chỉ nhận đồ uống đang kinh doanh. Mỗi đồ uống xuất hiện một lần với units nguyên dương. Tổng ít nhất hai đơn vị, có thể cùng loại. PUT thay toàn bộ danh sách. GET trả kèm tên, mã và trạng thái từng đồ uống. Trường `active` là lựa chọn của quản lý, `available` cho biết cả combo và mọi thành phần đều đang kinh doanh. Tồn kho được kiểm tra khi bán theo API của Toàn.

Với dữ liệu demo tạo mới, mã combo mẫu là DEMO-COMBO. Combo cũ từ trước khi bổ sung mã có thể có code null, vẫn có thể dùng itemId để tra cứu và bán.
