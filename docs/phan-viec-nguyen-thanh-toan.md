# Phần triển khai của Nguyễn Thành Toàn

Nguồn đối chiếu: thư mục `../Tailieu`, ưu tiên `Bao-cao-do-an-Nhom-05-De-tai-05.docx`, bảng C.1 (phân công); `Phân tích yêu cầu phần mềm.docx`, mục 2.3–2.6; `Thiết kế cơ sở dữ liệu.docx`, mục 4.6; `Tích hợp và sử dụng Salespoint.docx`, mục 5.2–5.5.

Phạm vi Toàn: khởi tạo Spring Boot + Salespoint, cấu hình CSDL, tồn kho/phiếu nhập, giỏ hàng, tính tiền, thanh toán tiền mặt mô phỏng, lưu đơn và snapshot, kiểm thử bán hàng/tồn kho. Giao diện Thymeleaf, quản trị tài khoản, tra cứu đơn và thống kê thuộc phần Hồ Thế Nguyên; quản trị danh mục/combo thuộc Nguyễn Thanh Tú.

Repo ban đầu chưa có mã nghiệp vụ. Các lớp trong `catalog` và `combo` là mô hình dùng chung tối thiểu để luồng kho/đơn hoạt động và được kiểm thử; chưa bổ sung màn hình hay dịch vụ CRUD của Tú. Dùng `AuthenticationManagement` của Salespoint làm đầu nối lấy người dùng thực từ phiên đăng nhập; phần tài khoản của Nguyên có thể dùng chung trực tiếp.

| Yêu cầu/tài liệu | Điểm triển khai |
| --- | --- |
| Khởi tạo, mục 5.1 | `BeverageShopApplication`, Salespoint 11.0.0, Spring Boot 4.1.1, Java 25 |
| CSDL, mục 4.6.1 | H2 dạng file mặc định, profile `mysql`, H2 bộ nhớ riêng khi kiểm thử |
| Product → SellableItem → Beverage/Combo, mục 4.6.2 | Các entity `catalog`, `combo`; kế thừa chiến lược ánh xạ của Product |
| Tiền VND, mục 5.5.3 | `Vnd`, `BeverageOrder.getTotal()` bắt đầu từ 0 VND |
| Tránh trừ kho hai lần, mục 5.5.2 | `salespoint.inventory.disable-updates=true` |

`BeverageOrder` kế thừa `Order` để sửa tổng VND theo chính phương án ở mục 5.5.3. Khi tạo đơn dùng `cart.addItemsTo(new BeverageOrder(seller.getId()))` thay cho `cart.createOrderFor(...)`, vì phương thức sau luôn tạo lớp `Order` gốc. Vẫn dùng Cart, OrderLine và vòng đời của OrderManagement do Salespoint cung cấp.

`ComboItem` được ánh xạ bằng `@ElementCollection` vào bảng `combo_item`, với khóa ngoại combo/đồ uống và ràng buộc duy nhất cặp `(combo_id, beverage_id)`. Đây là value object thuộc combo, không có vòng đời repository riêng.

Kiểm chứng nền tảng: `SalespointMappingTest` khởi động Spring/JPA, lưu cây sản phẩm/combo và tính giỏ mẫu 2 combo + 1 Coca-Cola = 76.000 VND.
