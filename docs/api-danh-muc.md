# API danh mục đồ uống (FR-04, UC-06)

Dùng phiên đăng nhập và CSRF như [API bán hàng](api-kho-ban-hang.md). Mọi thao tác ghi yêu cầu MANAGER. STAFF và MANAGER đều xem được chi tiết. Gửi JSON với Content-Type application/json.

| Phương thức | Đường dẫn | Kết quả |
| --- | --- | --- |
| POST | /api/beverages | 201, trả đồ uống và tạo kho 0 trong cùng giao dịch |
| GET | /api/beverages/{id} | Chi tiết đồ uống |
| PUT | /api/beverages/{id} | Thay toàn bộ thông tin, có thể bỏ code |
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
