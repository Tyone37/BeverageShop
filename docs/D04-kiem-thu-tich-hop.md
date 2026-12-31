# D04 — Kiểm thử tích hợp và phân quyền

Người phụ trách: Hồ Thế Nguyên. Bản tích hợp nền: `origin/develop` tại `d1475d9` (đã gộp danh mục/combo, tài khoản, tra cứu đơn và thống kê). Nhánh bàn giao: `test/nguyen-d04-integration`.

## Phạm vi và cách chạy

Kiểm tra sự phối hợp giữa account/statistics của Nguyên, catalog/combo của Tú và inventory/order của Toàn. `SystemIntegrationTest` dùng Spring Boot, MockMvc, cơ sở dữ liệu H2 riêng và các phiên đăng nhập thật qua Spring Security. Chỉ tài khoản quản lý ban đầu được tạo trực tiếp; nhân viên, đồ uống, combo, phiếu nhập và đơn bán đều được tạo qua endpoint ứng dụng. Không mock service nghiệp vụ và không bao toàn bộ test trong một giao dịch rollback, nhằm kiểm tra dữ liệu đã commit giữa các yêu cầu.

```powershell
# Chỉ hai kịch bản tích hợp mới
mvn -B -ntp test "-Dtest=SystemIntegrationTest"
# Toàn bộ kiểm thử và đóng gói; cần JDK 25, Maven và Chrome
mvn -B -ntp clean verify
```

H2 thử nghiệm dùng tên ngẫu nhiên trong `application-test.properties`, không sử dụng dữ liệu demo hay MySQL của người dùng. Báo cáo máy sinh tại `target/surefire-reports/`; không commit thư mục target. CI hiện có tự chạy toàn bộ test khi mở PR vào develop/main.

## Hai kịch bản xuyên suốt mới

| Mã | Thao tác | Kết quả cần đạt |
| --- | --- | --- |
| IT-01 | Quản lý tạo nhân viên, đồ uống 12.000 VND, combo 2 đơn vị giá 21.000 VND; nhập 10 đơn vị; nhân viên bán 2 combo + 1 đồ uống | Đơn 54.000 VND; kho còn 5; giỏ trống; lịch sử có 2 dòng và định lượng combo đúng; doanh thu ngày và ngày tương ứng trong báo cáo tháng khớp |
| IT-01a | Gửi lại cùng xác nhận; dùng nhân viên khác tìm/mở đơn; nhân viên mở thống kê | Không trừ kho/tăng doanh thu lần hai; tìm kiếm không trả đơn người khác, chi tiết trả 404; thống kê trả 403 |
| IT-01b | Quản lý đổi giá, ngừng bán đồ uống, rồi khóa người bán đang đăng nhập | Combo chứa đồ uống bị loại khỏi quầy; đơn cũ và doanh thu giữ nguyên; phiên nhân viên bị từ chối ở giỏ/lịch sử/chi tiết; quản lý vẫn xem được đơn |
| IT-02 | Bán 6 combo cần 12 đơn vị khi kho chỉ có 10 | HTTP 409 INSUFFICIENT_STOCK; kho còn 10, giỏ giữ 6 combo; không có đơn lịch sử của nhân viên và không tăng doanh thu |
| IT-02a | Nhập thêm 2 đơn vị rồi xác nhận lại đơn đang chờ | Thành công 126.000 VND; kho còn 0; đơn xuất hiện trong lịch sử và báo cáo doanh thu |

## Đối chiếu bộ kiểm thử hiện có

| Yêu cầu | Lớp kiểm thử |
| --- | --- |
| FR-01/02, vai trò, khóa tài khoản, biểu mẫu | AccountManagementTest, AccountBrowserTest |
| FR-03/04, danh mục/combo và tìm kiếm | CatalogApiTest |
| Nhập kho, giỏ, chốt đơn, giao dịch đồng thời và chống xác nhận lặp | InventoryServiceTest, CartServiceTest, CheckoutServiceTest, SalesApiTest |
| FR-12, phạm vi đơn và snapshot lịch sử | OrderQueryTest |
| EX-02/BR-18, COMPLETED, ngày/tháng, ngày nhuận, cận thời gian và quyền | StatisticsTest, StatisticsBrowserTest |
| Dữ liệu khởi tạo và ánh xạ Salespoint | DemoDataInitializerTest, SalespointMappingTest |
| Luồng phối hợp ba thành viên | SystemIntegrationTest |

## Kết quả kiểm chứng ngày 31/12/2026

- Hai ca `SystemIntegrationTest`: 2 đạt, 0 lỗi, 0 bỏ qua.
- Toàn bộ bản tích hợp: **79 ca đạt, 0 thất bại, 0 lỗi, 0 bỏ qua; BUILD SUCCESS**, gồm 64 ca trước đó, 13 ca danh mục/combo và 2 ca D04 mới.
- Đã chạy cả JUnit và Selenium, đóng gói executable JAR thành công. Không phát hiện lỗi nghiệp vụ cần sửa trong các kịch bản đã chạy.
- Để giữ ứng dụng đang chạy, lần kiểm chứng này dùng bản sao POM tạm tại gốc dự án, chỉ bổ sung `build.directory=${project.basedir}/target/d04-verification`, rồi chạy `mvn -o -B -ntp -f .d04-build.pom.xml clean verify`. Không thay dependency, mã nguồn hay cấu hình test; POM tạm đã được xóa sau khi chạy. `pom.xml` gốc không đổi.
- Minh chứng cục bộ: `target/d04-verify.log`, XML/TXT tại `target/d04-verification/surefire-reports/`, JAR tại `target/d04-verification/app-0.0.1-SNAPSHOT.jar`. Các artifact này không đưa vào Git; trên máy khác chạy lệnh chuẩn phía trên để tạo lại.

## Giới hạn bàn giao

MockMvc kiểm tra qua controller/security/service/database, không phải kiểm thử mạng hay trình duyệt. Các test Selenium hiện có bổ sung kiểm tra giao diện tài khoản, lịch sử và doanh thu; chưa có màn hình bán hàng để kiểm thử trọn luồng bằng trình duyệt.

Kết quả H2 không thay thế việc kiểm chứng MySQL. D05 (hướng dẫn cài đặt, dữ liệu và kịch bản demo) cùng cập nhật minh chứng vào báo cáo Word là phần bàn giao tiếp theo. Chưa xác nhận kết quả CI trên GitHub cho commit D04 chưa được push.
