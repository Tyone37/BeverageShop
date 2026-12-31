# Phần triển khai của Hồ Thế Nguyên

Đối chiếu ba tài liệu Nhóm 5: **Báo cáo tổng kết** (phụ lục C, chương 2–6), **Báo cáo yêu cầu** (ma trận phân quyền, FR/BR/NFR, Use Case) và **Hồ sơ UML** (Use Case, sơ đồ thành phần, lớp thiết kế và dữ liệu).

## Các mốc bàn giao riêng

| Mốc | Phạm vi | Trạng thái |
| --- | --- | --- |
| 1 | FR-01, FR-02; UC-01, UC-05: đăng nhập/đăng xuất và quản lý tài khoản nhân viên, giao diện Thymeleaf, kiểm thử | Đã triển khai trên `feature/nguyen-accounts` |
| 2 | FR-12, UC-04: tra cứu danh sách/chi tiết đơn theo quyền, đọc snapshot lịch sử | Chưa triển khai |
| 3 | EX-02, UC-09, BR-18: số đơn và doanh thu ngày/tháng, chỉ COMPLETED, chỉ MANAGER | Chưa triển khai |
| 4 | Giao diện danh mục/tồn kho/nhập hàng/giỏ/xác nhận bán; tích hợp dịch vụ của Tú và Toàn | Chưa triển khai |
| 5 | Hoàn thiện kiểm thử tích hợp, dữ liệu mẫu, hướng dẫn chạy và minh chứng báo cáo | Chưa triển khai |

Dừng sau từng mốc để người dùng kiểm tra và tự commit/push. Không ghi nhận các mốc còn lại là hoàn tất. Các tài liệu Word gốc chỉ dùng để đối chiếu, chưa chỉnh sửa nội dung hay kết quả kiểm thử trong đó.

## Đối chiếu thiết kế với mã đang có

- `UserAccount`, `Role`, mật khẩu và xác thực dùng Salespoint. Không tạo bảng tài khoản hoặc bộ mã hóa mật khẩu riêng.
- `AccountService.createStaff`, `updateStaff`, `setEnabled` tương ứng Hình 3.4 của hồ sơ UML. `currentSeller()` trong thiết kế được hiện thực bởi `CurrentActor.seller()` có sẵn, tiếp tục dùng chung cho kho và bán hàng.
- Kho/bán hàng của Toàn đã có `CartService`, `CheckoutService`, `SaleLineSnapshot`, `SoldComponent`, chống gửi xác nhận lặp và kiểm thử tranh chấp. Giữ nguyên luồng này.
- UML minh họa `Cart.createOrderFor()`, còn mã hiện tại dùng `BeverageOrder` để tính tổng VND. Giữ cách hiện thực đã kiểm chứng; không đổi ngược theo mã minh họa.
- `OrderQueryService` và `StatisticsService` chưa có. Khi làm mốc 2–3, phải kiểm tra quyền trước khi đọc snapshot; thống kê lấy đơn COMPLETED thông qua phần order theo sơ đồ thành phần.
- Phần CRUD danh mục/combo của Tú chưa có trong checkout hiện tại. Mốc giao diện phải tích hợp rõ phần này, không coi API chọn mặt hàng hiện có là đầy đủ FR-03/FR-04.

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

Trang chủ của mốc 1 chỉ cung cấp lối vào quản lý nhân viên. Các màn hình bán hàng và báo cáo sẽ bổ sung theo những mốc riêng bên trên. API kho/bán hàng vẫn có tại các đường dẫn trong `api-kho-ban-hang.md`.

### Kiểm thử

```powershell
mvn -B -ntp clean verify
```

Chỉ chạy tài khoản: `mvn test "-Dtest=AccountManagementTest,AccountBrowserTest"`. Test Selenium cần Chrome; Selenium Manager tìm driver. Ảnh kiểm tra giao diện nằm tại `target/account-screenshots/`, không đưa vào commit.

Môi trường kiểm chứng: Java 25.0.2, Maven 3.10.0, H2. Chưa kiểm chứng MySQL trong mốc này.

Kết quả kiểm thử mốc 1: **47 ca đạt, 0 thất bại, 0 lỗi, 0 bỏ qua**. Gồm 35 ca sẵn có, 11 ca `AccountManagementTest` và 1 ca `AccountBrowserTest`. Đã xem ảnh giao diện đăng nhập, tạo tài khoản, danh sách trên desktop và cửa sổ nhỏ; bảng nhân viên cuộn ngang khi thiếu chiều rộng.
