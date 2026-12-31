# D05 — Hướng dẫn cài đặt, dữ liệu mẫu và trình diễn

Người phụ trách: Hồ Thế Nguyên. Tài liệu dùng với bản mã đã tích hợp danh mục/combo, kho/bán hàng, tài khoản, lịch sử và thống kê. Kết quả kiểm thử xem [D04](D04-kiem-thu-tich-hop.md).

## 1. Chuẩn bị và đóng gói

Cần Git, JDK 25, Maven 3.9 trở lên và Google Chrome để chạy Selenium. Máy đã kiểm chứng: Windows 11, Java 25.0.2, Maven 3.10.0. Lần build đầu cần kết nối mạng để tải dependency/driver. H2 đã kèm trong ứng dụng; chạy demo không cần cài MySQL.

Nếu chưa có mã nguồn:

```powershell
git clone https://github.com/Tyone37/Drink-shop-manager.git
cd Drink-shop-manager
git switch develop
```

Với máy đã có dự án, mở PowerShell trong thư mục có `pom.xml` (máy hiện tại là `D:\Drink-shop-manager`). Chạy `git status` trước khi cập nhật. Chỉ đổi nhánh khi đã commit hoặc cất thay đổi đang làm; `git pull --ff-only` cập nhật nhánh đang đứng theo upstream, không tự chuyển sang develop. Trước khi D05 được gộp, nội dung mới nằm ở nhánh `docs/nguyen-d05-guide`.

```powershell
java -version
mvn -v
mvn -B -ntp clean verify
```

`mvn -v` phải hiển thị Java 25. Nếu cần chọn JDK trên máy hiện tại:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25.0.2'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
```

Kết quả cần có `BUILD SUCCESS` và `target/app-0.0.1-SNAPSHOT.jar`. Windows có thể khóa JAR đang chạy: dừng đúng cửa sổ server bằng Ctrl+C trước khi clean/build lại. Không chạy hai tiến trình trên cùng file H2.

Để chạy mã mới trong lúc vẫn giữ server cũ, có thể dùng `mvn spring-boot:run` với profile, cổng và đường dẫn CSDL riêng ở mục 4. Lệnh này chạy từ mã nguồn, không cần ghi đè JAR cũ.

## 2. Khởi động demo thông thường

Nhập hai mật khẩu trong cùng cửa sổ sẽ chạy Java. Không có mật khẩu mặc định trong repository.

```powershell
$env:DEMO_MANAGER_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Mật khẩu manager' -AsSecureString)).Password
$env:DEMO_STAFF_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Mật khẩu staff01' -AsSecureString)).Password
java -jar target/app-0.0.1-SNAPSHOT.jar --spring.profiles.active=demo
```

Chờ log báo ứng dụng đã khởi động, mở http://localhost:8080/login. Dừng bằng Ctrl+C trong cửa sổ server.

| Tài khoản | Vai trò | Chức năng |
| --- | --- | --- |
| manager | MANAGER | Quản lý nhân viên, danh mục/combo, nhập kho, xem mọi đơn và thống kê |
| staff01 | STAFF | Xem mặt hàng/tồn kho, bán hàng, xem đơn do mình bán |

Ứng dụng phục vụ bán tại quầy, hiện không có vai trò khách hàng hoặc trang khách tự đặt hàng. Quản lý tạo thêm STAFF qua `/accounts`; dùng cửa sổ ẩn danh hoặc trình duyệt khác để đăng nhập tài khoản thứ hai. Các tab trong cùng phiên trình duyệt dùng chung đăng nhập.

Mật khẩu môi trường chỉ dùng khi tạo tài khoản lần đầu. Với CSDL cũ, phải dùng mật khẩu đã tạo trước đó; nhập biến môi trường mới không đặt lại mật khẩu hay mở khóa tài khoản. Vẫn cần cung cấp hai biến khi khởi động profile demo.

## 3. Dữ liệu mẫu và nơi lưu

`DemoDataInitializer` chạy khi bật profile `demo` và tạo dữ liệu còn thiếu:

| Mã | Mặt hàng | Giá VND | Tồn ban đầu |
| --- | --- | ---: | ---: |
| DEMO-COCA330 | Coca-Cola 330 ml | 12.000 | 20 |
| DEMO-SPRITE330 | Sprite 330 ml | 10.000 | 15 |
| DEMO-COMBO | Bộ giải khát: 2 Coca-Cola + 1 Sprite | 32.000 | Không có kho riêng |

- Số dư ban đầu không phải phiếu nhập; lịch sử nhập ban đầu trống. Tạo phiếu nhập bằng API nếu cần trình diễn nghiệp vụ nhập hàng.
- Không tạo sẵn đơn bán: ban đầu lịch sử trống, doanh thu bằng 0. Mục 5 tạo một giao dịch thật để có dữ liệu đối chiếu.
- Khởi động lại không tạo trùng dữ liệu mẫu, không khôi phục giá/tồn đã thay đổi và không xóa đơn cũ. Combo demo ở CSDL rất cũ có thể chưa có mã, vẫn dùng được itemId.
- H2 demo lưu trong `data/beverageshop-demo.mv.db`; profile mặc định dùng `data/beverageshop.mv.db`. Đường dẫn tương đối tính từ thư mục chạy lệnh, nên luôn chạy từ gốc dự án.
- Test dùng H2 bộ nhớ riêng, không dùng file demo. Không commit `data/`, `target/`, mật khẩu hay file `.env`.

## 4. Tạo bộ demo mới, giữ nguyên dữ liệu cũ

Sau khi nhập hai biến mật khẩu ở mục 2, dùng tên CSDL mới theo thời điểm. Ví dụ dưới đây chạy ở cổng 8081 để không đụng server 8080:

```powershell
$demoRunId = Get-Date -Format 'yyyyMMdd-HHmmss-fff'
$demoDbUrl = "jdbc:h2:file:./data/demo-$demoRunId;DB_CLOSE_ON_EXIT=FALSE"
java -jar target/app-0.0.1-SNAPSHOT.jar --spring.profiles.active=demo --server.port=8081 "--spring.datasource.url=$demoDbUrl"
```

Nếu JAR cũ đang chạy và muốn chạy mã nguồn mới thay vì đóng gói lại, dùng lệnh sau **thay cho** lệnh `java` trên:

```powershell
mvn spring-boot:run "-Dspring-boot.run.profiles=demo" "-Dspring-boot.run.arguments=--server.port=8081 --spring.datasource.url=$demoDbUrl"
```

Mở http://localhost:8081/login. Ghi lại tên `data/demo-<thời điểm>` nếu muốn mở lại đúng bộ dữ liệu này. Mỗi tên mới là một bộ tài khoản/kho/đơn riêng. Không cần xóa database cũ để làm lại demo. Mọi bước dưới đây phải dùng cùng cổng của bộ demo vừa chạy.

## 5. Kịch bản trình diễn xuyên suốt

### Bước A — Tài khoản và phân quyền

1. Đăng nhập `manager`, mở `/accounts`, tạo nhân viên `staff02` với email chưa dùng và mật khẩu ít nhất 8 ký tự.
2. Mở cửa sổ ẩn danh, đăng nhập `staff01`. Trang chủ có Tra cứu đơn hàng, không có lối vào quản lý nhân viên/thống kê.
3. Dùng dữ liệu mới ở mục 4 để số liệu sau đây khớp chính xác. Trên dữ liệu cũ, đối chiếu mức tăng/giảm thay vì giả định kho và doanh thu ban đầu bằng mẫu.

### Bước B — Lập giỏ và xem báo giá bằng staff01

Bản hiện tại có giao diện tài khoản/lịch sử/thống kê; danh mục, nhập kho và bán hàng được thao tác qua API. Trên tab đã đăng nhập `staff01`, mở Developer Tools → Console. Đọc và chạy đoạn dưới trên chính origin ứng dụng. Đoạn này thêm giỏ và lập báo giá, chưa chốt đơn:

```javascript
var d05Csrf = await fetch('/api/csrf').then(r => r.json());
var d05Api = async function(path, method = 'GET', data) {
  var response = await fetch('/api/' + path, {
    method,
    headers: {'Content-Type': 'application/json', [d05Csrf.headerName]: d05Csrf.token},
    ...(data === undefined ? {} : {body: JSON.stringify(data)})
  });
  if (response.redirected) throw new Error('Phiên đã hết hạn; đăng nhập lại và lấy CSRF mới.');
  var result = await response.json();
  if (!response.ok) { console.error(result); throw new Error(result.message || result.code); }
  return result;
};
var d05Cart = await d05Api('cart');
if (d05Cart.lines.length) throw new Error('Giỏ đang có hàng; kiểm tra giỏ trước khi chạy demo.');
var d05Items = await d05Api('sale-items');
var d05Combo = d05Items.find(i => i.productName === 'Bộ giải khát');
var d05Coke = d05Items.find(i => i.productName === 'Coca-Cola 330 ml');
if (!d05Combo || !d05Coke) throw new Error('Thiếu mặt hàng demo đang bán; kiểm tra dữ liệu/profile.');
await d05Api('cart/items', 'POST', {itemId: d05Combo.itemId, quantity: 2});
await d05Api('cart/items', 'POST', {itemId: d05Coke.itemId, quantity: 1});
var d05Quote = await d05Api('checkout/review', 'POST');
console.table(d05Quote.lines);
console.log('Tổng cần xác nhận:', d05Quote.total); // 76000 trên dữ liệu mới
```

### Bước C — Xác nhận rồi đối chiếu

Sau khi kiểm tra báo giá, chạy riêng đoạn này:

```javascript
var d05Confirmation = {requestKey: d05Quote.requestKey, quoteVersion: d05Quote.quoteVersion};
var d05Sale = await d05Api('checkout/confirm', 'POST', d05Confirmation);
console.log(d05Sale); // COMPLETED, total: 76000, replayed: false
console.table(await d05Api('inventory')); // Coca: 15, Sprite: 13 trên dữ liệu mới
console.log(await d05Api('cart')); // lines: []
console.log('Chi tiết đơn:', location.origin + '/orders/' + d05Sale.orderId);
```

Nếu nhận `QUOTE_CHANGED`/`QUOTE_EXPIRED`, xem báo giá mới trong lỗi, review lại và kiểm tra trước khi xác nhận; không tự chạy lại phần thêm món. Thiếu kho trả 409 và giữ giỏ; sửa số lượng hoặc nhờ quản lý nhập thêm.

1. Mở `/orders`, ghi lại mã đơn; chi tiết phải có 2 combo + 1 Coca, tổng 76.000 VND và định lượng 2 Coca + 1 Sprite trên mỗi combo.
2. Đăng nhập `staff02` ở một phiên khác, mở URL đơn vừa ghi: phải nhận 404; danh sách của staff02 không có đơn này.
3. Quay lại manager, mở `/statistics`, chọn ngày bán: trên bộ demo mới có 1 đơn, doanh thu 76.000 VND. Chọn tháng chứa ngày bán: tổng 76.000 VND, ngày tương ứng có 1 đơn, các ngày còn lại bằng 0.
4. Trong tab Console của staff01 còn giữ các biến, gửi lại `await d05Api('checkout/confirm', 'POST', d05Confirmation)`: cùng orderId, `replayed: true`; kho và doanh thu không đổi.
5. Manager khóa staff01 tại `/accounts`; phiên staff01 mở `/orders` bị từ chối. Manager vẫn xem được đơn và doanh thu. Mở khóa sau khi trình diễn để dùng lại nhân viên.

Ngày/tháng tính theo thời gian máy chủ. Nếu chạy sát nửa đêm, chọn ngày hiển thị trên đơn. Giữ múi giờ máy chủ ổn định giữa các lần chạy.

### Bước D — Nhập kho (tùy phần trình diễn của nhóm)

Đăng nhập manager, lấy CSRF và khai báo lại hàm `d05Api` ở đầu bước B trong phiên quản lý (không chạy đoạn thêm giỏ). Sau đó:

```javascript
var d05Beverages = await d05Api('beverages?q=DEMO-COCA330');
var d05Beverage = d05Beverages.find(i => i.code === 'DEMO-COCA330');
if (!d05Beverage) throw new Error('Không tìm thấy Coca demo.');
console.log(await d05Api('inventory/receipts', 'POST', {beverageId: d05Beverage.itemId, quantity: 5}));
console.table(await d05Api('inventory/receipts?beverageId=' + encodeURIComponent(d05Beverage.itemId)));
```

Kho Coca tăng 5; phiếu có số lượng, người nhập và thời gian. Nhập kho không tạo doanh thu. Chi tiết CRUD xem [API danh mục](api-danh-muc.md), [API kho/bán hàng](api-kho-ban-hang.md).

## 6. Kiểm thử và minh chứng bàn giao

```powershell
mvn test "-Dtest=DemoDataInitializerTest,SystemIntegrationTest"
mvn test "-DexcludedGroups=selenium"
mvn -B -ntp clean verify
```

Không cần chạy cả ba lệnh liên tiếp; chọn phạm vi cần kiểm tra. Lệnh cuối gồm toàn bộ test và đóng gói. Mốc D04 ban đầu có 79 ca đạt; sau khi bổ sung 8 ca đúng Bảng 6.2, toàn bộ có 87 ca đạt (xem tài liệu D04). D05 chỉ cập nhật hướng dẫn, không thay nghiệp vụ hoặc tạo đơn tự động vào dữ liệu người dùng.

Kiểm chứng D05 ngày 31/12/2026: chạy lại `DemoDataInitializerTest` và `SystemIntegrationTest` bằng Maven offline, **3 ca đạt, 0 lỗi, 0 bỏ qua; BUILD SUCCESS**. Đã kiểm tra liên kết file trong hướng dẫn và đối chiếu cấu hình/profile/endpoint với mã nguồn. Đây là kết quả test tự động liên quan; chưa chạy lại từng thao tác Console thủ công trong tài liệu hoặc kiểm chứng MySQL. Log cục bộ: `target/d05-check.log`.

Lưu mã commit, log build và ảnh đăng nhập, quản lý nhân viên, chi tiết đơn, báo cáo ngày/tháng để bổ sung chương 6 và phụ lục phân công trong báo cáo tổng kết. Ghi kết quả thực chạy, không thay mục “chờ chạy” bằng kết quả chưa kiểm chứng. Bản Word cập nhật D04/D05 đã có trong `docs/Nhóm 5 - Báo cáo tổng kết - D04-D05.docx`; file gốc Downloads được giữ nguyên. Kết quả mới nhất của các ca Bảng 6.2 xem tài liệu D04; kiểm thử thủ công vẫn là mục riêng.

## 7. MySQL và xử lý lỗi thường gặp

Cấu hình MySQL ở [README](../README.md#cấu-hình-mysql). Dùng `--spring.profiles.active=demo,mysql` khi cần tạo mẫu trên MySQL, nhập DB_USERNAME/DB_PASSWORD cùng hai mật khẩu demo. Không truyền URL H2 ở mục 4 khi chạy MySQL. Nhóm cần kiểm chứng riêng bằng MySQL trước khi công bố hỗ trợ đã thử nghiệm; các kết quả hiện tại là H2.

| Hiện tượng | Kiểm tra/cách xử lý |
| --- | --- |
| Port 8080/8081 already in use | Dừng đúng server bằng Ctrl+C hoặc chọn cổng khác; dùng URL cùng cổng |
| H2 database already in use | Không mở hai server trên cùng file; chọn database riêng như mục 4 |
| Không đăng nhập được dù nhập mật khẩu môi trường mới | CSDL có tài khoản cũ nên mật khẩu không đổi; dùng mật khẩu cũ hoặc bộ demo riêng |
| Không thấy tài khoản/mặt hàng mẫu | Kiểm tra profile demo, hai biến môi trường và đường dẫn CSDL |
| Không có nút đặt hàng | Hiện thao tác bán hàng bằng API ở mục 5; tài khoản khách tự mua chưa thuộc hệ thống |
| Doanh thu 0 | Phải chốt đơn COMPLETED, chọn đúng ngày/tháng, cùng database/server |
| 403 khi gọi API | Kiểm tra vai trò, tài khoản bị khóa và CSRF lấy từ phiên hiện tại |
| Build báo release version 25 not supported | Kiểm tra JDK mà `mvn -v` đang dùng, chỉnh JAVA_HOME |
| clean không xóa được JAR | JAR đang được Java sử dụng; dừng đúng server trước khi build |
| Selenium không chạy | Kiểm tra Chrome, mạng tải driver; chạy JUnit riêng chỉ xác nhận phần không dùng trình duyệt |

Các bản JAR dưới `target/d04-verification/` hay tên `app-statistics-preview.jar` là artifact kiểm chứng cục bộ trước đây, không có sẵn khi clone Git. Hướng dẫn chính dùng JAR tiêu chuẩn do người nhận tự build từ mã nguồn.
