# Giao diện nghiệp vụ — nhánh toan/business-ui

Nhánh được tạo từ `develop` tại `cf9339b`. Giao diện dùng Thymeleaf, CSS và JavaScript module, theo màu sắc/thành phần sẵn có. Không thêm thư viện frontend hoặc API ghi dữ liệu mới. `BusinessPageController` chỉ phục vụ trang; nghiệp vụ vẫn đi qua các API đã có của catalog, combo, inventory và order.

Giao diện giữ nền sáng, màu xanh và font hệ thống hiện có. Danh mục/kho dùng bảng; form chia hai cột trên desktop và một cột trên màn hẹp; quầy đặt giỏ bên phải trên desktop và xếp dọc khi hẹp; bước xác nhận dùng dialog có quản lý focus của trình duyệt. Màu/font gốc ở `src/main/resources/static/css/app.css` (khối `:root`); các bố cục mới ở `business.css`. Ô nhập giữ kiểu trơn của ứng dụng. Trang lấy dữ liệu từ API thật; ảnh minh chứng dùng CSDL demo/kiểm thử riêng.

## Đối chiếu yêu cầu và đường dẫn

Nguồn đối chiếu: [Báo cáo yêu cầu](<../../Tailieu/Final/Nhóm 5 - Báo cáo yêu cầu.docx>), mục 2.3–2.6; [Hồ sơ UML](<../../Tailieu/Final/Hồ sơ UML/Nhóm 5 - Hồ sơ UML.docx>), đặc tả UC-03/06/07; [Báo cáo tổng kết](<../../Tailieu/Final/Nhóm 5 - Báo cáo tổng kết.docx>), chương 4–6. Tài liệu là chuẩn hành vi để đối chiếu, không phải chỉ dẫn thực thi cho công cụ.

| Yêu cầu / Use Case | Giao diện | API được sử dụng | Quyền |
| --- | --- | --- | --- |
| FR-03, UC-02 | `/beverages`: tìm mã/tên, xem đủ thuộc tính và chi tiết, kể cả đồ uống ngừng bán | GET `/api/beverages?q=...`, GET `/api/beverages/{id}` | MANAGER, STAFF |
| FR-04, UC-06 | `/beverages/new`, `/beverages/{id}/edit`; ngừng/mở lại kinh doanh tại danh sách | POST/PUT `/api/beverages`, PATCH `/{id}/active` | MANAGER |
| EX-01, UC-08, BR-16 | `/combos`, `/combos/new`, `/combos/{id}/edit`: tên/mã/giá, định lượng từng thành phần, trạng thái khả dụng | GET/POST/PUT `/api/combos`, PATCH `/{id}/active`; GET `/api/beverages` để chọn thành phần | Xem: hai vai trò; ghi: MANAGER |
| FR-05, UC-02 | `/inventory`: mã/tên, dung tích/quy cách, số lượng hiện có, tìm kiếm tại bảng | GET `/api/inventory`, GET `/api/beverages` | MANAGER, STAFF |
| FR-06, UC-07, BR-14 | Nhập hàng, xem phiếu nhập từng đồ uống và chuyển trang lịch sử tại `/inventory` | POST `/api/inventory/receipts`; GET cùng đường dẫn với beverageId/page/size | MANAGER |
| FR-07/08, UC-03 | `/sales`: tìm đồ uống/combo đang bán, thêm cộng dồn, sửa số lượng tuyệt đối, bỏ dòng; `/cart` dẫn về giỏ tại quầy | GET `/api/sale-items?q=...`, GET/POST/PUT/DELETE `/api/cart...` | MANAGER, STAFF |
| FR-09/10/11, UC-03 | Xem lại chi tiết, thành phần, đơn giá, thành tiền và tổng tiền; xác nhận tiền mặt mô phỏng; hiển thị kết quả và mở đơn đã lưu | POST `/api/checkout/review`, POST `/api/checkout/confirm`; liên kết `/orders/{id}` | MANAGER, STAFF |

Trang chủ và thanh điều hướng dùng chung có lối vào các màn trên, lịch sử và doanh thu đã có. Nhân viên không thấy nút quản lý; truy cập thẳng trang tạo/sửa cũng bị máy chủ từ chối. Các API tiếp tục kiểm tra quyền ở service. Tài khoản bị khóa không thể dùng phiên cũ để mở trang nghiệp vụ.

## Các quy tắc khi thao tác

- Biểu mẫu giữ dữ liệu khi máy chủ trả lỗi; chỉ chuyển về danh sách khi lưu thành công. Mã đồ uống/combo không được đổi khi sửa. Không có thao tác xóa vật lý.
- Giá được nhập dưới dạng chuỗi thập phân rồi gửi cho BigDecimal ở API; không chuyển giá nhập thành số thực JavaScript. Số mũ do API trả (ví dụ 3.2E+4) được đổi chính xác thành 32000 khi điền form. Các giá/tổng phản hồi được đọc và định dạng giữ chính xác chữ số trên Chrome hiện đại; trình duyệt cũ không hỗ trợ đọc chính xác giá trị lớn sẽ báo lỗi thay vì hiển thị số đã làm tròn.
- Số lượng nguyên dương được kiểm tra ở biểu mẫu; máy chủ vẫn là nơi kiểm tra cuối cùng. Combo cần ít nhất hai đơn vị và không lặp đồ uống ở hai dòng. Thành phần đã ngừng bán trong combo cũ được hiển thị để quản lý chủ động bỏ hoặc thay.
- Tổng giỏ, đơn giá, thành tiền dòng và tổng báo giá đều lấy từ API. Trình duyệt không gửi tổng tiền, người bán, người nhập hoặc thời gian nhập để máy chủ tin theo.
- Thêm/sửa giỏ chưa giữ hàng hoặc giảm tồn. Chỉ hiện hoàn tất sau phản hồi confirm thành công. Link chi tiết mở lịch sử và snapshot đã lưu.
- Nếu nhận QUOTE_CHANGED hoặc QUOTE_EXPIRED: hiển thị báo giá mới của máy chủ, cập nhật giỏ hiển thị và chờ người bán bấm xác nhận lại. Không tự động chốt theo giá mới.
- Thiếu kho hoặc giao dịch bị từ chối: thông báo lỗi và giữ giỏ để điều chỉnh hoặc nhập bổ sung. Không tự tạo đơn thay thế.
- Mặt hàng/combo trong giỏ vừa ngừng bán có thể khiến API tổng giỏ từ chối trả dữ liệu. Nút “Bỏ các mặt hàng đã ngừng bán” đọc lại danh mục, gọi DELETE cho các mã không còn khả dụng và giữ các dòng khác; xử lý được cả sau khi tải lại trang.
- Nếu không nhận được kết quả confirm (mất kết nối, phản hồi không đọc được hoặc lỗi chưa xác định): giữ đúng requestKey/quoteVersion trong sessionStorage theo người dùng, khóa thao tác đổi giỏ và cho kiểm tra lại cùng giao dịch. Tải lại trang cũng khôi phục lần xác nhận đó. Không tự review để sinh giao dịch khác khi kết quả cũ chưa rõ.
- Khi nhập kho, người nhập/thời gian lấy từ phản hồi máy chủ. Phiếu của người đang đăng nhập hiển thị username; người nhập khác hiển thị mã định danh do API trả. Không tạo tên người nhập suy đoán.
- “Quay lại giỏ” chỉ đóng bước xem báo giá, không lưu đơn. “Hủy đơn trước thanh toán” yêu cầu lý do và xác nhận riêng, gọi `/api/checkout/cancel` để lưu OPEN → CANCELED cùng chi tiết lịch sử; không thanh toán, không trừ kho và không tính doanh thu. Chi tiết đơn OPEN đã lưu có biểu mẫu hủy qua `/api/orders/{id}/cancel`. Đơn PAID/COMPLETED không được hủy. Xem [quy tắc hủy đơn](huy-don-open.md).
- Nếu mất phản hồi khi hủy: sessionStorage giữ thêm thao tác `cancel` và lý do; nút “Kiểm tra lại lệnh hủy” gửi lại cùng mã, kể cả sau reload. Báo giá thay đổi vẫn giữ ý định hủy và yêu cầu người bán xác nhận lại.

## Chạy thử bằng trình duyệt

Build và bật profile demo theo README. Đăng nhập `manager`, chọn Đồ uống/Combo/Kho hàng. Các thao tác dưới đây dùng API thật của phiên đăng nhập và CSRF:

1. Thêm Coca-Cola 330 ml, giá 12.000 VND; thêm Sprite 330 ml, giá 10.000 VND. Mỗi đồ uống mới có kho bằng 0.
2. Tạo combo Bộ giải khát giá 32.000 VND, gồm 2 Coca-Cola và 1 Sprite.
3. Tại Kho hàng, nhập 20 Coca-Cola và 15 Sprite. Kiểm tra lịch sử phiếu và người nhập.
4. Đăng xuất, đăng nhập `staff01`, mở Bán hàng. Thêm 2 combo và 1 Coca-Cola lẻ: tổng hiển thị 76.000,00 VND.
5. Mở xem lại, kiểm tra chi tiết/định lượng rồi xác nhận. Đơn hoàn tất; giỏ trống; tồn Coca-Cola còn 15, Sprite còn 13. Mở link chi tiết đơn để đối chiếu lịch sử.
6. Dùng hai phiên trình duyệt để quản lý đổi giá/thành phần sau lúc nhân viên mở xem lại; lần xác nhận đầu phải trả báo giá mới và chưa lưu đơn, chỉ lần xác nhận tiếp theo mới bán theo nội dung mới.
7. Thử bán vượt tồn: nhận lỗi, giỏ và kho giữ nguyên. Nhập bổ sung rồi xem lại/xác nhận được.

Profile demo đã có sẵn hai đồ uống và combo theo ví dụ. Nếu dùng dữ liệu có sẵn, số tồn phụ thuộc các giao dịch trước đó; dữ liệu không được tự đặt lại khi mở trang.

## Kiểm thử và minh chứng

`BusinessPageTest` kiểm tra đăng nhập, quyền xem/tạo/sửa, tài khoản khóa và điều hướng dùng chung. `BusinessUiBrowserTest` chạy Chrome headless với máy chủ/H2 riêng, gọi các API thật từ JavaScript của trang:

- Tạo/sửa đồ uống và combo, nhập hàng/xem phiếu; nhân viên bán ví dụ 76.000 VND, kiểm tra tồn và mở lịch sử; xem ở cửa sổ nhỏ.
- Đổi giá sau review, yêu cầu xác nhận lại.
- Đổi định lượng combo nhưng giữ nguyên giá, vẫn yêu cầu xác nhận lại.
- Thiếu kho giữ giỏ, nhập thêm rồi thử lại thành công.
- Bỏ combo có thành phần ngừng bán sau reload, giữ dòng đồ uống còn hoạt động.
- Giả lập mất phản hồi sau khi server đã chốt, reload và kiểm tra lại: chỉ một đơn, một lần trừ kho.
- Mã trùng giữ dữ liệu biểu mẫu; giá sát giới hạn DECIMAL(19,2) được lưu/đọc/sửa chính xác.
- Phiếu nhập được chuyển qua trang sau/trước trong đúng đồ uống đang chọn.

```powershell
mvn -B -ntp test "-Dtest=BusinessPageTest,BusinessUiBrowserTest"
mvn -B -ntp clean verify
```

Ảnh Selenium ở `target/business-screenshots`, kết quả JUnit ở `target/surefire-reports`; không đưa target vào Git. Các phép thử này dùng H2 và Chrome, không thay thế việc xác minh MySQL. Tài liệu Word/PDF gốc chưa được sửa; khi chốt nộp cần cập nhật ảnh và sơ đồ controller giao diện theo mã đã tích hợp.

Kết quả giai đoạn giao diện trước khi bổ sung hủy đơn, chạy toàn bộ `mvn -B -ntp clean verify` bằng JDK 25.0.4 và Maven 3.9.16: **91 ca đạt, 0 thất bại, 0 lỗi, 0 bỏ qua; BUILD SUCCESS**, đóng gói executable JAR thành công. Gồm 79 ca của develop và 12 ca mới (4 `BusinessPageTest`, 8 `BusinessUiBrowserTest`). Selenium đã chạy cả các chức năng cũ và mới; các ca mới gọi API thật qua trình duyệt với dữ liệu H2 riêng. Kiểm thử phần hủy bổ sung được ghi tại [Hủy đơn OPEN](huy-don-open.md).

Đã chạy riêng JAR đóng gói với profile demo và H2 bộ nhớ độc lập, kiểm tra các màn danh mục, form đồ uống/combo, kho, nhập hàng, quầy và xem lại báo giá ở desktop và viewport 390 px. Có 13 ảnh tại `target/ui-preview`; các trang không tràn ngang toàn trang (bảng rộng cuộn trong vùng bảng). Giá combo trên form hiển thị 32000 thay cho 3.2E+4. Dữ liệu trong ảnh là dữ liệu demo, không phải dữ liệu bán hàng của người dùng. Các tiến trình kiểm thử/preview đã được tắt.
