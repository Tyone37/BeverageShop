# BeverageShop

Ứng dụng cửa hàng đồ uống dùng **Java 25, Spring Boot 4.1.1 và Salespoint 11.0.0**. Backend hỗ trợ quản lý và tìm kiếm đồ uống, combo, nhập kho, giỏ hàng, tính tiền VND, thanh toán tiền mặt mô phỏng và lưu lịch sử đơn hàng.

[Mapping yêu cầu và phân công](docs/phan-viec-nguyen-thanh-toan.md) · [API và tích hợp](docs/api-kho-ban-hang.md) · [Quy ước nhóm](CONTRIBUTING.md).

## Giao diện nghiệp vụ

Sau đăng nhập, dùng thanh điều hướng hoặc mở các trang:

| Trang | Địa chỉ | Quyền |
| --- | --- | --- |
| Quầy bán hàng và giỏ | `/sales` | Quản lý, Nhân viên |
| Danh mục đồ uống, xem chi tiết | `/beverages` | Hai vai trò; thêm/sửa/ngừng bán chỉ Quản lý |
| Combo và thành phần | `/combos` | Hai vai trò; quản lý combo chỉ Quản lý |
| Tồn kho, nhập hàng và phiếu nhập | `/inventory` | Hai vai trò xem kho; nhập/xem phiếu chỉ Quản lý |
| Lịch sử đơn hàng | `/orders` | Nhân viên xem đơn của mình, Quản lý xem toàn bộ |
| Doanh thu ngày/tháng | `/statistics` | Quản lý |

Giao diện mới gọi lại các API hiện có và giữ CSRF. Xem [mapping giao diện và kịch bản trình diễn](docs/giao-dien-nghiep-vu.md). Khi báo giá đổi, giao diện hiển thị giá/thành phần mới và yêu cầu xác nhận lại. Nếu mất phản hồi lúc chốt, kiểm tra lại đúng giao dịch đang chờ trước khi bán tiếp.

Quầy có chức năng **Hủy đơn trước thanh toán** theo BR-10: lưu OPEN → CANCELED cùng snapshot và lý do, không trừ kho/ghi nhận doanh thu. Nhân viên chỉ hủy đơn của mình, quản lý được hủy đơn OPEN trong hệ thống; PAID/COMPLETED bị từ chối. Xem [luồng hủy, API và mapping hồ sơ](docs/huy-don-open.md).

## Kiểm tra và build

Cần JDK 25 và Maven 3.9. Maven phải chạy bằng đúng JDK 25. Ví dụ PowerShell trên máy hiện tại:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25.0.2'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
mvn -v
mvn -B -ntp clean verify
```

Các kiểm thử JUnit chạy bằng H2 bộ nhớ, mỗi Spring context có CSDL riêng. Không cần MySQL, tài khoản hay dữ liệu được tạo thủ công. Bộ kiểm thử có ca hai luồng với giao dịch thật cho bán chai cuối cùng và gửi trùng mã xác nhận. Các kiểm thử Selenium chạy Chrome headless cho tài khoản, lịch sử, doanh thu và giao diện nghiệp vụ mới; cần cài Chrome để chạy đầy đủ. Có thể chạy riêng JUnit bằng `mvn test -DexcludedGroups=selenium`.

Sau build, chạy bằng `java -jar target/app-0.0.1-SNAPSHOT.jar`. Cấu hình mặc định lưu H2 tại `data/beverageshop`; dữ liệu được giữ sau khi khởi động lại. Dùng profile demo dưới đây để có tài khoản quản lý ban đầu cùng mặt hàng mẫu; quản lý có thể tạo thêm nhân viên trên giao diện `/accounts`.

## Chạy demo độc lập

Đặt hai mật khẩu qua môi trường rồi bật profile `demo`:

```powershell
$env:DEMO_MANAGER_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Mật khẩu quản lý demo' -AsSecureString)).Password
$env:DEMO_STAFF_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Mật khẩu nhân viên demo' -AsSecureString)).Password
java -jar target/app-0.0.1-SNAPSHOT.jar --spring.profiles.active=demo
```

Mở [trang đăng nhập](http://localhost:8080/login). Tài khoản `manager` có vai trò MANAGER, `staff01` có vai trò STAFF; mật khẩu là giá trị đã nhập ở trên. Sau đăng nhập, mở [quầy bán hàng](http://localhost:8080/sales) hoặc [kho hàng](http://localhost:8080/inventory). API và giao diện dùng cùng phiên đăng nhập, giữ CSRF của Spring Security.

Demo lưu riêng tại `data/beverageshop-demo`, có Coca-Cola 330 ml giá 12.000 VND, Sprite 330 ml giá 10.000 VND và combo “Bộ giải khát” giá 32.000 VND gồm 2 Coca-Cola + 1 Sprite. Số dư kho ban đầu lần lượt là 20 và 15; những số dư mẫu này không phải phiếu nhập. Khởi động lại không tạo trùng mặt hàng, không đặt lại mật khẩu và không cộng lại tồn kho đã bán. Mật khẩu môi trường chỉ dùng khi tạo tài khoản lần đầu.

Xem [ví dụ bán 2 combo + 1 Coca-Cola](docs/api-kho-ban-hang.md#chạy-thử-trên-trình-duyệt). Kết quả là 76.000 VND, trừ đúng 5 Coca-Cola và 2 Sprite, đơn ở trạng thái COMPLETED.

## Cấu hình MySQL

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/beverageshop?createDatabaseIfNotExist=true&connectionTimeZone=Asia/Ho_Chi_Minh'
$env:DB_USERNAME = Read-Host 'Tên đăng nhập MySQL'
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Mật khẩu MySQL' -AsSecureString)).Password
java -jar target/app-0.0.1-SNAPSHOT.jar --spring.profiles.active=mysql
```

Profile `mysql` dùng cùng entity/repository và driver MySQL, mức cô lập READ_COMMITTED. Nếu cần cả dữ liệu demo trên MySQL, đặt thêm hai biến mật khẩu demo và dùng `--spring.profiles.active=demo,mysql` (profile `mysql` đứng sau để chọn đúng datasource). Các thay đổi hiện đã được kiểm chứng trên H2; cần chạy lại trên MySQL với thông tin kết nối của nhóm trước khi nộp. Hibernate `ddl-auto=update` phục vụ phát triển đồ án; schema được sinh từ entity, không chạy một bộ SQL tạo bảng khác song song.

## Tích hợp công việc nhóm

- Tú đã tích hợp [API danh mục, combo và tìm kiếm](docs/api-danh-muc.md) với kho và giỏ hàng (FR-03, FR-04, EX-01). Xem các ca kiểm thử trong `CatalogApiTest`.
- Nguyên đã tích hợp quản trị tài khoản, Thymeleaf, `OrderQueryService`, thống kê và kiểm thử D04. Dùng UserAccount/Role của Salespoint; `CurrentActor` đọc người dùng hiện tại và kiểm tra trạng thái hoạt động. Tra cứu đơn lọc quyền trước khi lấy snapshot. Doanh thu chỉ lấy đơn COMPLETED.
- Toàn bổ sung giao diện danh mục/combo, kho/phiếu nhập và quầy bán hàng trên các API đã tích hợp; xem [mapping giao diện](docs/giao-dien-nghiep-vu.md).
- Luồng bán hàng đã có API cùng DTO để Thymeleaf gọi. `OrderController` chỉ xóa Cart khi `CheckoutService.confirm()` đã commit; gửi lại cùng mã xác nhận trả về cùng đơn và không xóa một giỏ mua mới.

Các thay đổi được kiểm tra qua pull request trước khi gộp vào `develop`.
