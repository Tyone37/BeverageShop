# Phần triển khai của Hồ Thế Nguyên

Đối chiếu ba tài liệu Nhóm 5: **Báo cáo tổng kết** (phụ lục C, chương 2–6), **Báo cáo yêu cầu** (ma trận phân quyền, FR/BR/NFR, Use Case) và **Hồ sơ UML** (Use Case, sơ đồ thành phần, lớp thiết kế và dữ liệu).

## Các mốc bàn giao riêng

| Mốc | Phạm vi | Trạng thái |
| --- | --- | --- |
| 1 | FR-01, FR-02; UC-01, UC-05: đăng nhập/đăng xuất và quản lý tài khoản nhân viên, giao diện Thymeleaf, kiểm thử | Đã triển khai trên `feature/nguyen-accounts` |
| 2 | FR-12, UC-04: tra cứu danh sách/chi tiết đơn theo quyền, đọc snapshot lịch sử | Đã triển khai trên `feature/nguyen-order-history` |
| 3 | EX-02, UC-09, BR-18: số đơn và doanh thu ngày/tháng, chỉ COMPLETED, chỉ MANAGER | Đã triển khai trên `feature/nguyen-revenue-statistics` |
| 4 | Tích hợp giao diện các nghiệp vụ còn lại theo phân công thống nhất của nhóm | Chưa triển khai; không tự nhận phần bán hàng của Toàn |
| 5a | D04: kiểm thử tích hợp và phân quyền trên bản chung | Có `SystemIntegrationTest` và 8 ca `ReportAcceptanceTest` đúng Bảng 6.2; xem [D04](D04-kiem-thu-tich-hop.md) |
| 5b | D05: dữ liệu mẫu và hướng dẫn cài đặt/chạy demo | Đã có bộ mẫu qua profile demo và [hướng dẫn D05](D05-huong-dan-cai-dat-du-lieu-mau.md); kịch bản bán thật để đối chiếu lịch sử/doanh thu |
| 5c | Minh chứng và kết quả trong báo cáo Word | Đã cập nhật bản `Nhóm 5 - Báo cáo tổng kết - D04-D05.docx` trong docs; giữ file gốc. Chưa nghiệm thu đầy đủ luồng thủ công 7 bước |

Dừng sau từng mốc để người dùng kiểm tra và tự commit/push. Không ghi nhận các mốc còn lại là hoàn tất. Các tài liệu Word gốc chỉ dùng để đối chiếu, chưa chỉnh sửa nội dung hay kết quả kiểm thử trong đó.

## Đối chiếu thiết kế với mã đang có

- `UserAccount`, `Role`, mật khẩu và xác thực dùng Salespoint. Không tạo bảng tài khoản hoặc bộ mã hóa mật khẩu riêng.
- `AccountService.createStaff`, `updateStaff`, `setEnabled` tương ứng Hình 3.4 của hồ sơ UML. `currentSeller()` trong thiết kế được hiện thực bởi `CurrentActor.seller()` có sẵn, tiếp tục dùng chung cho kho và bán hàng.
- Kho/bán hàng của Toàn đã có `CartService`, `CheckoutService`, `SaleLineSnapshot`, `SoldComponent`, chống gửi xác nhận lặp và kiểm thử tranh chấp. Giữ nguyên luồng này.
- UML minh họa `Cart.createOrderFor()`, còn mã hiện tại dùng `BeverageOrder` để tính tổng VND. Giữ cách hiện thực đã kiểm chứng; không đổi ngược theo mã minh họa.
- `OrderQueryService` đã bổ sung tại mốc 2, kiểm tra quyền trước khi đọc snapshot. Mốc 3 bổ sung `StatisticsService` dùng `OrderQueryService.completedOrders(start, end)` theo sơ đồ thành phần; cả hai service đều giới hạn MANAGER đang hoạt động.
- Bản tích hợp `develop` tại `d1475d9` đã có CRUD danh mục/combo của Tú và các phần tài khoản, tra cứu, thống kê của Nguyên. D04 kiểm tra phối hợp với kho/bán hàng của Toàn qua endpoint thực. Tài liệu giao giao diện Thymeleaf chung cho Nguyên nhưng không phân định từng màn hình; theo trao đổi với người dùng, chưa triển khai màn hình bán hàng, giữ nghiệp vụ bán hàng thuộc Toàn.

## Mốc 1: tài khoản và phân quyền

| Yêu cầu | Hiện thực |
| --- | --- |
| FR-01, UC-01 | `/login` tiếng Việt, xác thực Salespoint; POST `/logout` kết thúc phiên |
| FR-02, UC-05 | `AccountService`, `AccountController`, `StaffForm`, `templates/account` |
| BR-09, NFR-03 | Service yêu cầu MANAGER, kiểm tra tài khoản hiện tại vẫn hoạt động bằng `CurrentActor`; cả URL và lời gọi service đều được kiểm thử |
| BR-11 | Tên đăng nhập duy nhất; khóa/mở khóa bằng `enabled`, không xóa tài khoản; kiểm thử đơn COMPLETED và snapshot vẫn còn |
| NFR-01 | Biểu mẫu tiếng Việt, lỗi theo trường, giữ thông tin hồ sơ khi sai, không điền lại mật khẩu |
| NFR-02 | Tạo mật khẩu bằng `UserAccountManagement` và `UnencryptedPassword`; DTO hiển thị không chứa mật khẩu |
| NFR-07 | Kiểm thử Spring/MockMvc và Selenium chạy Chrome headless, H2 bộ nhớ riêng |

### Quy ước dữ liệu của mốc này

- Tên đăng nhập 3–50 ký tự ASCII: chữ, số, dấu `.`, `_`, `-`; bỏ khoảng trắng hai đầu, không cho đổi sau khi tạo.
- Mật khẩu ban đầu 8–64 ký tự, tối đa 72 byte UTF-8 để tương thích bộ mã hóa của framework; không cắt hoặc tự thay đổi mật khẩu.
- Nhập họ/tên đệm và tên riêng (mỗi trường tối đa 100 ký tự), email hợp lệ tối đa 254 ký tự. Salespoint yêu cầu email không trùng, biểu mẫu hiển thị lỗi cụ thể khi gặp email đã dùng.
- Luôn tạo STAFF đang hoạt động. Không nhận quyền từ biểu mẫu, không sửa mật khẩu/tên đăng nhập qua thao tác cập nhật hồ sơ.
- Chỉ quản lý tài khoản có STAFF và không có MANAGER, tránh sửa/khóa tài khoản quản lý qua URL nhân viên.
- Khóa được kiểm tra khi đăng nhập và khi gọi nghiệp vụ trong phiên đang mở. Mở khóa cho phép đăng nhập lại. Không có thao tác xóa vật lý.

### Chạy thử

Khởi chạy profile `demo` theo README với hai biến mật khẩu môi trường. Mở `http://localhost:8080/login`, đăng nhập `manager`, chọn **Quản lý nhân viên**.

1. Tạo một nhân viên bằng username và email chưa dùng.
2. Sửa họ tên/email, kiểm tra danh sách hiển thị mới.
3. Mở trình duyệt/phiên riêng, đăng nhập tài khoản vừa tạo.
4. Quay lại quản lý để khóa nhân viên; phiên nhân viên truy cập `/` hoặc `/api/cart` phải bị từ chối, đăng nhập mới cũng thất bại.
5. Mở khóa; nhân viên đăng nhập lại được, nhưng truy cập `/accounts` vẫn bị từ chối.
6. Đăng xuất, mở lại trang bảo vệ phải chuyển về đăng nhập.

Trang chủ có lối vào quản lý nhân viên và (từ mốc 2) lịch sử đơn hàng. Các màn hình bán hàng và báo cáo sẽ bổ sung theo những mốc riêng bên trên. API kho/bán hàng vẫn có tại các đường dẫn trong `api-kho-ban-hang.md`.

### Kiểm thử

```powershell
mvn -B -ntp clean verify
```

Chỉ chạy tài khoản: `mvn test "-Dtest=AccountManagementTest,AccountBrowserTest"`. Test Selenium cần Chrome; Selenium Manager tìm driver. Ảnh kiểm tra giao diện nằm tại `target/account-screenshots/`, không đưa vào commit.

Môi trường kiểm chứng: Java 25.0.2, Maven 3.10.0, H2. Chưa kiểm chứng MySQL trong mốc này.

Kết quả kiểm thử mốc 1: **47 ca đạt, 0 thất bại, 0 lỗi, 0 bỏ qua**. Gồm 35 ca sẵn có, 11 ca `AccountManagementTest` và 1 ca `AccountBrowserTest`. Đã xem ảnh giao diện đăng nhập, tạo tài khoản, danh sách trên desktop và cửa sổ nhỏ; bảng nhân viên cuộn ngang khi thiếu chiều rộng.

## Mốc 2: tra cứu đơn hàng theo quyền

- `OrderQueryService.visibleOrders(q)` dùng `OrderManagement.findBy(currentUser)` cho STAFF; MANAGER dùng `findAll`. Không nhận định danh người bán hoặc vai trò từ client để xác định phạm vi truy cập.
- `detail(id)` kiểm tra tài khoản đang hoạt động và quyền sở hữu trước khi đọc `SaleLineSnapshotRepository`. Đơn ngoài phạm vi và đơn không tồn tại đều trả 404 cùng thông báo. Tài khoản bị khóa hoặc không có vai trò phù hợp trả 403.
- DTO chi tiết chứa tên mặt hàng, số lượng, đơn giá, thành tiền và thành phần combo từ snapshot lúc bán. Tổng đơn lấy từ Order đã lưu; không lấy giá hay định lượng hiện tại trong Catalog.
- Người bán hiển thị bằng username của tài khoản hiện có. Hồ sơ họ tên có thể đổi, nhưng username không được sửa qua giao diện tài khoản; đơn của nhân viên đã khóa vẫn được quản lý xem.
- `/orders`: danh sách mới nhất trước, tìm theo một phần mã đơn hoặc username người bán, không phân biệt hoa/thường, từ khóa tối đa 100 ký tự. Tìm kiếm luôn nằm trong phạm vi quyền đã lọc.
- `/orders/{id}`: mã đơn, thời điểm tạo giao dịch, người bán, trạng thái tiếng Việt, các dòng hàng và định lượng từng thành phần trên một combo. Hiển thị tiền với hai chữ số thập phân để không làm mất phần lẻ mà mô hình VND hiện tại cho phép.
- Khi số dòng snapshot không khớp đơn, trả 409 và thông báo thiếu dữ liệu lịch sử; không dựng lại hóa đơn bằng giá hiện tại.

Mốc này cung cấp giao diện Thymeleaf và service, chưa bổ sung JSON API, phân trang, lọc khoảng thời gian hoặc thống kê doanh thu. Danh sách được tải trong phạm vi người dùng rồi lọc/sắp xếp trong bộ nhớ, phù hợp quy mô đồ án; cần bổ sung truy vấn phân trang khi dữ liệu lớn. Không thay đổi quy trình chốt đơn, trừ kho hoặc dữ liệu đã lưu.

Chạy thử: dùng API bán hàng hiện có để tạo đơn bằng hai tài khoản khác nhau, đăng nhập từng nhân viên và chọn **Tra cứu đơn hàng** trên trang chủ. Mỗi nhân viên chỉ thấy đơn của mình; sao chép URL đơn của người kia phải nhận 404. Đăng nhập quản lý để xem cả hai; sửa tên/giá/thành phần danh mục rồi mở đơn cũ để kiểm tra thông tin lịch sử.

Kiểm thử riêng: `mvn test -Dtest=OrderQueryTest`. Các ca dùng hai người bán thật, đơn được tạo qua `CheckoutService` và snapshot thực. Ca Selenium gắn tag `selenium`; ảnh lưu trong `target/order-screenshots/`. Cơ sở dữ liệu kiểm thử là H2, chưa kiểm chứng MySQL.

Kết quả kiểm chứng mốc 2: `mvn -o -B -ntp clean verify` **BUILD SUCCESS**, đóng gói JAR thành công; **56 ca đạt, 0 thất bại, 0 lỗi, 0 bỏ qua** (47 ca cũ và 9 ca tra cứu đơn mới, gồm Selenium). Đã xem ảnh danh sách và chi tiết trên Chrome desktop/cửa sổ nhỏ. Kiểm thử xác nhận quyền sở hữu trước khi truy vấn snapshot, từ chối tài khoản bị khóa, giữ lịch sử sau khi sửa danh mục và cho quản lý xem đơn của nhân viên đã khóa.

## Mốc 3: thống kê doanh thu ngày/tháng

- EX-02, UC-09, BR-18: `StatisticsService.dailyRevenue(date)` và `monthlyRevenue(month)` chỉ cộng số tiền thực tế của đơn `COMPLETED`. Đơn OPEN, PAID, CANCELED không được tính. Không nhân lại giá danh mục hoặc cộng thêm giá thành phần combo.
- Đọc đơn qua `OrderQueryService.completedOrders(start, end)` và `OrderManagement.findBy(Interval)`, không truy cập kho hay sửa đơn. Truy vấn lọc lại cận cuối để kỳ là `[00:00 ngày đầu, 00:00 ngày kế tiếp/kế tháng)`, không đếm đơn đầu kỳ sau vào kỳ trước.
- Kỳ dùng `dateCreated` của đơn theo thời gian máy chủ, cùng `BusinessTime` với luồng chốt đơn. Trong ứng dụng hiện tại tạo/hoàn tất đơn diễn ra cùng một giao dịch. Đây không phải thời điểm xác nhận hoàn tất riêng cho đơn nháp kéo dài nhiều ngày. Máy chạy demo hiện dùng múi giờ Việt Nam; khi triển khai cần giữ múi giờ máy chủ ổn định vì dữ liệu hiện lưu `LocalDateTime` không kèm múi giờ.
- Báo cáo ngày hiển thị số đơn, tổng VND và các đơn để đối chiếu với lịch sử. Báo cáo tháng hiển thị đủ ngày trong tháng (kể cả ngày doanh thu 0), có liên kết mở báo cáo ngày. Kỳ không có đơn trả 0, không báo lỗi.
- `/statistics` mặc định ngày hiện tại; `/statistics?period=day&date=2026-12-31`; `/statistics?period=month&month=2026-12`. Biểu mẫu từ chối ngày/tháng không hợp lệ, năm ngoài 1900–9998 và kỳ không hỗ trợ với HTTP 400.
- Chỉ quản lý thấy lối vào **Thống kê doanh thu** trên trang chủ. Máy chủ và service từ chối STAFF hoặc quản lý bị khóa bằng 403; truy cập chưa đăng nhập chuyển tới đăng nhập. Ẩn liên kết không thay thế kiểm tra quyền.
- Tổng tiền dùng BigDecimal, giữ phần lẻ và hiển thị hai chữ số thập phân. Việc đổi giá danh mục không ảnh hưởng doanh thu đã lưu.

Chạy thử: build/chạy demo theo README, đăng nhập `manager`, chọn **Thống kê doanh thu**, chọn ngày hoặc tháng. Nếu chưa tạo đơn hoàn tất, số đơn và doanh thu đều bằng 0. Mốc này không bổ sung màn hình bán hàng, không tạo đơn giả vào dữ liệu demo.

Kiểm thử riêng: `mvn test "-Dtest=StatisticsTest,StatisticsBrowserTest"`. JUnit kiểm tra loại trừ OPEN/PAID/CANCELED, tiền lẻ, giữ giá lịch sử, mốc 00:00, ngày nhuận, giao năm, kỳ trống, dữ liệu sai và phân quyền ở service/HTTP. Selenium tạo một đơn thực 76.000 VND qua CheckoutService trên H2 thử nghiệm, mở báo cáo ngày/tháng và đi tới chi tiết đơn. Ảnh tại `target/statistics-screenshots/` không đưa vào commit. Chưa kiểm chứng MySQL; dữ liệu của một kỳ được tổng hợp trong bộ nhớ, cần tối ưu truy vấn khi quy mô lớn.

Kết quả mốc 3: `mvn -o -B -ntp test` đạt **64 ca, 0 thất bại, 0 lỗi, 0 bỏ qua** (56 ca cũ và 8 ca mới). Đã kiểm tra lại giao diện bằng Chrome sau khi điều chỉnh bố cục và xem ảnh desktop/cửa sổ nhỏ. Do người dùng đang chạy JAR cũ và muốn giữ ứng dụng hoạt động, build bằng bản POM tạm chỉ đổi `finalName` thành `app-statistics-preview`, chạy verify với `StatisticsBrowserTest` đạt và tạo executable JAR thành công. POM tạm đã được xóa; `pom.xml` gốc không đổi.

Bản mới tại `target/app-statistics-preview.jar`. Khi sẵn sàng, dừng ứng dụng cũ rồi chạy `java -jar target/app-statistics-preview.jar --spring.profiles.active=demo` với các biến mật khẩu demo như README, sau đó đăng nhập quản lý và mở `/statistics`. Ứng dụng đang chạy không tự nhận thay đổi mã nguồn. Chạy build chuẩn ở lần sau cần dừng JAR cũ trước để Windows không khóa file đích.
