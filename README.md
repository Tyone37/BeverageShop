# BeverageShop

Ứng dụng cửa hàng đồ uống dùng **Java 25, Spring Boot 4.1.1 và Salespoint 11.0.0**. Backend hỗ trợ quản lý và tìm kiếm đồ uống, combo, nhập kho, giỏ hàng, tính tiền VND, thanh toán tiền mặt mô phỏng và lưu lịch sử đơn hàng.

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

- Tú đã tích hợp [API danh mục, combo và tìm kiếm](docs/api-danh-muc.md) với kho và giỏ hàng (FR-03, FR-04, EX-01). Xem các ca kiểm thử trong `CatalogApiTest`.
- Nguyên: bổ sung quản trị tài khoản, Thymeleaf, `OrderQueryService` và thống kê. Dùng UserAccount/Role của Salespoint; `CurrentActor` đọc người dùng hiện tại và kiểm tra trạng thái hoạt động. Tra cứu đơn phải lọc quyền trước khi lấy snapshot. Doanh thu chỉ lấy đơn COMPLETED.
- Luồng bán hàng đã có API cùng DTO để Thymeleaf gọi. `OrderController` chỉ xóa Cart khi `CheckoutService.confirm()` đã commit; gửi lại cùng mã xác nhận trả về cùng đơn và không xóa một giỏ mua mới.

Các thay đổi được kiểm tra qua pull request trước khi gộp vào `develop`.
