# BeverageShop

Ứng dụng cửa hàng đồ uống dùng **Java 25, Spring Boot 4.1.1 và Salespoint 11.0.0**. Nền tảng của **Nguyễn Thành Toàn** gồm ứng dụng/CSDL, tồn kho, phiếu nhập, Cart của Salespoint, tính tiền VND, chốt đơn tiền mặt mô phỏng và lưu lịch sử giá/thành phần combo. Mốc 1 của **Hồ Thế Nguyên** bổ sung đăng nhập/đăng xuất tiếng Việt và quản lý tài khoản nhân viên bằng Thymeleaf.

[Phân công và tiến độ phần Hồ Thế Nguyên](docs/phan-viec-ho-the-nguyen.md): đăng nhập `manager` với profile demo rồi mở `/accounts` để tạo, sửa hồ sơ, khóa/mở khóa nhân viên. `/orders` cho nhân viên xem đơn mình lập, quản lý xem toàn bộ; tìm theo mã đơn/người bán và xem chi tiết giá/thành phần combo lúc bán. Mốc 3 bổ sung `/statistics` cho quản lý xem số đơn hoàn tất và doanh thu theo ngày/tháng. Màn hình bán hàng chưa được triển khai trong các mốc này.

[Mapping yêu cầu và phân công](docs/phan-viec-nguyen-thanh-toan.md) · [API và tích hợp](docs/api-kho-ban-hang.md) · [Quy ước nhóm](CONTRIBUTING.md).

## Kiểm tra và build

Cần JDK 25 và Maven 3.9. Maven phải chạy bằng đúng JDK 25. Ví dụ PowerShell trên máy hiện tại:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25.0.2'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
mvn -v
mvn -B -ntp clean verify
```

Các kiểm thử JUnit chạy bằng H2 bộ nhớ, mỗi Spring context có CSDL riêng. Không cần MySQL, tài khoản hay dữ liệu được tạo thủ công. Bộ kiểm thử có ca hai luồng với giao dịch thật cho bán chai cuối cùng và gửi trùng mã xác nhận. `AccountBrowserTest` kiểm thử luồng tài khoản bằng Chrome headless; cần cài Chrome để chạy đầy đủ. Có thể chạy riêng JUnit bằng `mvn test -DexcludedGroups=selenium`.

Sau build, chạy bằng `java -jar target/app-0.0.1-SNAPSHOT.jar`. Cấu hình mặc định lưu H2 tại `data/beverageshop`; dữ liệu được giữ sau khi khởi động lại. Dùng profile demo dưới đây để có tài khoản quản lý ban đầu cùng mặt hàng mẫu; quản lý có thể tạo thêm nhân viên trên giao diện `/accounts`.

## Chạy demo độc lập

Đặt hai mật khẩu qua môi trường rồi bật profile `demo`:

```powershell
$env:DEMO_MANAGER_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Mật khẩu quản lý demo' -AsSecureString)).Password
$env:DEMO_STAFF_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Mật khẩu nhân viên demo' -AsSecureString)).Password
java -jar target/app-0.0.1-SNAPSHOT.jar --spring.profiles.active=demo
```

Mở [trang đăng nhập](http://localhost:8080/login). Tài khoản `manager` có vai trò MANAGER, `staff01` có vai trò STAFF; mật khẩu là giá trị đã nhập ở trên. Sau đăng nhập, mở [mặt hàng bán](http://localhost:8080/api/sale-items) hoặc [tồn kho](http://localhost:8080/api/inventory). API dùng cùng phiên đăng nhập và giữ CSRF của Spring Security.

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

- Tú: dùng các mô hình `SellableItem`, `Beverage`, `Combo`, `ComboItem` và các Catalog hiện có để bổ sung quản trị danh mục/combo. Trong giao dịch tạo Beverage mới, gọi `inventoryService.initialize(beverage)` để tạo kho bằng 0. Không tạo kho cho Combo.
- Nguyên: đã bổ sung quản trị tài khoản, `OrderQueryService`, `StatisticsService` và Thymeleaf cho tài khoản/lịch sử đơn/thống kê. Dùng UserAccount/Role của Salespoint; `CurrentActor` đọc người dùng hiện tại và kiểm tra trạng thái hoạt động. Tra cứu đơn lọc quyền trước khi lấy snapshot. Doanh thu chỉ lấy đơn COMPLETED trong kỳ theo thời gian máy chủ.
- Luồng bán hàng đã có API cùng DTO để Thymeleaf gọi. `OrderController` chỉ xóa Cart khi `CheckoutService.confirm()` đã commit; gửi lại cùng mã xác nhận trả về cùng đơn và không xóa một giỏ mua mới.

Các nhánh nối tiếp: `feature/nguyen-accounts`, `feature/nguyen-order-history`, `feature/nguyen-revenue-statistics`. Bàn giao từng chức năng để người dùng tự commit/push; không gộp trực tiếp vào `develop`.
