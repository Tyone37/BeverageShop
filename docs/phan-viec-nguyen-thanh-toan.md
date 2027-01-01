# Phần triển khai của Nguyễn Thành Toàn

## Bổ sung giao diện nghiệp vụ trên toan/business-ui

Theo yêu cầu hoàn thiện giao diện, nhánh `toan/business-ui` được tạo từ develop `cf9339b`, bổ sung các trang đồ uống/combo, tồn kho/nhập hàng/phiếu nhập và quầy bán hàng/giỏ/thanh toán. Các trang gọi API đã có của Tú, Toàn và các phần lịch sử của Nguyên; không viết lại service nghiệp vụ. Xem [mapping giao diện, phân quyền và kịch bản trình diễn](giao-dien-nghiep-vu.md).

Các mục phía dưới ghi lại phạm vi và kết quả của giai đoạn triển khai kho/bán hàng ban đầu (35 kiểm thử), không phải tổng kiểm thử hiện tại. Bản bổ sung giao diện có `BusinessPageTest` và `BusinessUiBrowserTest`, chạy cùng bộ kiểm thử tích hợp của develop. Không sửa các tệp báo cáo Word/PDF gốc.

## Giai đoạn kho và bán hàng ban đầu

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
| FR-05, FR-06, UC-02, UC-07, BR-14 | `InventoryService`, `StockReceipt`, `StockReceiptRepository` |
| BR-15, BR-17, NFR-04 | `StockDemand` cộng dồn và sắp xếp mã; `BeverageInventory.findForUpdate()` khóa bi quan |
| BR-09, NFR-03 | `CurrentActor`, kiểm tra quyền trên service bằng Spring Security và tài khoản Salespoint còn hoạt động |
| FR-07, FR-08, BR-01–BR-05 | `CartService`, `SaleQuoteFactory`, `CartSummary`, `QuotedLine`; dùng Cart/Quantity của Salespoint |
| BR-16, BR-17, EX-01 (bán combo) | Mở rộng combo thành `StockDemand`, cộng dồn hàng lẻ và mọi thành phần rồi sắp theo mã |
| FR-09–FR-11, UC-03, BR-06–BR-08, BR-10 | `CheckoutService` (Facade), `OrderManagement` của Salespoint; giao dịch review tách khỏi giao dịch confirm |
| BR-08, mục 4.6.3–4.6.4 | `SaleLineSnapshot` khóa ghép order/item, liên kết duy nhất với OrderLine, `SoldComponent` lưu định lượng tại thời điểm bán |
| Chống bấm xác nhận hai lần, mục 4.6.3 | `CheckoutRequest` tạo từ review, khóa bi quan trong confirm, gắn người bán/phiên bản/đơn duy nhất |
| FR-07–FR-11, NFR-01, NFR-03 | `OrderController`, `SaleSession`: Cart theo phiên/người bán, đồng bộ thao tác, xóa giỏ sau commit; trả báo giá mới khi 409 |
| FR-05–FR-06, UC-07 | `InventoryController`: API xem kho, nhập kho và lịch sử phiếu nhập có phân trang |

`BeverageOrder` kế thừa `Order` để sửa tổng VND theo chính phương án ở mục 5.5.3. Khi tạo đơn dùng `cart.addItemsTo(new BeverageOrder(seller.getId()))` thay cho `cart.createOrderFor(...)`, vì phương thức sau luôn tạo lớp `Order` gốc. Vẫn dùng Cart, OrderLine và vòng đời của OrderManagement do Salespoint cung cấp.

`ComboItem` được ánh xạ bằng `@ElementCollection` vào bảng `combo_item`, với khóa ngoại combo/đồ uống và ràng buộc duy nhất cặp `(combo_id, beverage_id)`. Đây là value object thuộc combo, không có vòng đời repository riêng.

Kiểm chứng nền tảng: `SalespointMappingTest` khởi động Spring/JPA, lưu cây sản phẩm/combo và tính giỏ mẫu 2 combo + 1 Coca-Cola = 76.000 VND.

`InventoryServiceTest` kiểm tra khởi tạo kho bằng 0, nhập hàng và người nhập từ phiên, số lượng không hợp lệ, rollback khi lưu phiếu lỗi, từ chối STAFF gọi trực tiếp service nhập kho. `InventoryService.initialize(beverage)` phải được gọi trong giao dịch tạo đồ uống của `CatalogService`; không tạo bản ghi kho cho combo.

`CartServiceTest` kiểm tra cộng dồn dòng trùng, thay số lượng tuyệt đối, xóa món, giỏ độc lập, số lượng không hợp lệ, combo chứa đồ uống ngừng bán và báo giá thay đổi khi danh mục đổi giá/định lượng. `CartSummary.contentVersion()` mã hóa nội dung bằng trường có tiền tố độ dài để so sánh chính xác; đây không phải giá/tổng tiền tin cậy từ client.

`CheckoutServiceTest` kiểm tra thanh toán hỗn hợp, thiếu tổng nhu cầu, đổi giá/định lượng/giỏ, ngừng bán sau review, rollback khi thanh toán/lưu snapshot/hoàn tất thất bại, giữ lịch sử sau sửa danh mục, gửi lặp sau khi xóa giỏ, sai phiên bản/người bán. Hai ca chạy bằng hai luồng và hai giao dịch thật kiểm tra tranh chai cuối cùng và gửi đồng thời cùng mã xác nhận.

Lưu ý ánh xạ thực tế so với thiết kế logic: `SoldComponent` là `@ElementCollection` thuộc snapshot trong bảng `sold_component`, có khóa ngoại ghép và unique `(order_id,item_id,beverage_code)`. `UserAccount` và `OrderLine` của Salespoint 11 có constructor private nên các quan hệ tới chúng dùng EAGER; dùng LAZY sẽ lỗi khi Hibernate tạo runtime proxy. Quan hệ còn lại và tập thành phần vẫn tải lười, chuyển sang DTO trong giao dịch.

`SalesApiTest` kiểm tra luồng HTTP từ thêm giỏ tới chốt đơn, giỏ sau commit/retry, nhận báo giá mới và xác nhận lại, kiểm soát MANAGER/STAFF, số lượng thập phân/âm/0/tràn int, CSRF, tách phiên/đổi người bán, giữ giỏ khi thiếu hàng, đăng nhập bằng mật khẩu Salespoint và tài khoản bị khóa trong phiên cũ. Các endpoint là đầu nối cho Thymeleaf, chưa phải giao diện web hoàn chỉnh của Nguyên.

Profile `demo` và `DemoDataInitializer` dùng `DataInitializer` của Salespoint, chỉ phục vụ chạy thử độc lập phần Toàn trước khi tích hợp dữ liệu mẫu đầy đủ của Nguyên. Mật khẩu lấy từ môi trường, tạo bằng UserAccountManagement; không đặt mật khẩu sẵn trong mã. `DemoDataInitializerTest` kiểm chứng đăng nhập được và chạy lại không đặt lại tồn/nhân đôi mặt hàng. `/api/sale-items` cung cấp danh sách chọn món tối thiểu; không thay CRUD/tìm kiếm danh mục của Tú.

Giới hạn của giai đoạn ban đầu: OPEN/PAID là trạng thái trung gian trong giao dịch chốt đơn nguyên tử; chưa có luồng lưu/hủy đơn nháp riêng. Bản bổ sung `toan/cancel-order` đã triển khai OPEN → CANCELED, xem [luồng hủy và mapping hiện tại](huy-don-open.md); vẫn không có chức năng lưu/khôi phục đơn nháp dài hạn. H2 đã được dùng để kiểm thử JPA, rollback, tranh chấp và HTTP; profile MySQL có cấu hình/driver nhưng cần xác minh lại với CSDL và tài khoản của nhóm. Các chức năng FR-01–FR-04, FR-12, EX-02 cùng giao diện quản trị đầy đủ vẫn theo đúng phân công cho Tú/Nguyên.

## Kết quả kiểm chứng

Chạy `mvn -B -ntp clean verify` bằng JDK 25.0.4: **35 kiểm thử, 0 thất bại, 0 lỗi, 0 bỏ qua**, tạo thành công executable JAR.

| Bộ kiểm thử | Số ca | Trọng tâm |
| --- | ---: | --- |
| SalespointMappingTest | 1 | JPA, cây kế thừa, tổng VND |
| InventoryServiceTest | 5 | Kho, nhập hàng, quyền và rollback |
| CartServiceTest | 5 | Giỏ, định lượng combo, đổi giá, tràn số không làm sửa giỏ |
| CheckoutServiceTest | 13 | Chốt đơn, snapshot, rollback, idempotency và hai ca đồng thời |
| SalesApiTest | 10 | HTTP, chọn món, CSRF, phân quyền, phiên, báo giá mới, đăng nhập và khóa tài khoản |
| DemoDataInitializerTest | 1 | Tài khoản demo và không đặt lại kho/tạo trùng khi chạy lại |

Chạy thử executable JAR trên cổng tạm với H2 dạng file ngoài repo: đăng nhập thật qua form/CSRF, bán 2 combo + 1 Coca-Cola được **76.000 VND**, kho còn **15 Coca-Cola / 13 Sprite**. Dừng và chạy lại JAR trên cùng CSDL: vẫn giữ tồn kho 15/13, cùng mã đơn và trả `replayed=true` khi gửi lại mã xác nhận cũ từ một phiên đăng nhập mới. Tiến trình chạy thử đã được dừng sau kiểm tra.
