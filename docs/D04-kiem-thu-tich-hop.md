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
| Đúng dữ liệu TC-01–TC-08 của Bảng 6.2 | ReportAcceptanceTest |

## Bổ sung test đúng Bảng 6.2

`ReportAcceptanceTest` gồm 8 phương thức `tc01_...` đến `tc08_...`, chạy bằng `mvn test "-Dtest=ReportAcceptanceTest"`. Mỗi ca dùng dữ liệu riêng và phiên đăng nhập thật. Không có giao dịch bao ngoài test để che mất lỗi commit/rollback. Các spy chỉ gây lỗi có chủ đích ở TC-06; các nghiệp vụ khác gọi triển khai thật.

| Mã | Kiểm tra tự động chính xác |
| --- | --- |
| TC-01 | STAFF bị 403 với POST/PUT đồ uống, PATCH giá/trạng thái đồ uống, POST/PUT/PATCH trạng thái combo và POST nhập kho. Gửi CSRF hợp lệ để kiểm tra quyền nghiệp vụ; giá, trạng thái, tồn và phiếu nhập không bị thay đổi. |
| TC-02 | 2 Coca 12.000 + 1 Sprite 10.000: thành tiền dòng 24.000/10.000, tổng giỏ 34.000 VND. |
| TC-03 | 0 và -2 ở thêm giỏ/nhập kho: HTTP 400, INVALID_INPUT và message không rỗng; không sửa giỏ, tồn hoặc tạo phiếu. Đây là phản hồi API, chưa xác nhận thông báo trên màn hình bán/nhập kho. |
| TC-04 | NG02 tồn 2, mua 3: HTTP 409 INSUFFICIENT_STOCK; thông báo có mã hàng/số lượng, giỏ giữ nguyên, tồn vẫn 2 và không tạo đơn. |
| TC-05 | Kho 20 Coca/15 Sprite; bán 2 combo (2 Coca + 1 Sprite) và 1 Coca: 76.000 VND, COMPLETED đã lưu, tồn 15/13, giỏ trống. |
| TC-06 | Lần lượt giả lập lỗi thanh toán, lưu snapshot và hoàn tất đơn sau trừ kho: đơn/snapshot không tăng, tồn giữ nguyên, giỏ giữ nguyên, mã xác nhận chưa gắn đơn. |
| TC-07 | Bán 1 Coca 12.000; sửa giá 15.000 rồi ngừng bán: dữ liệu danh mục mới đúng, tổng/đơn giá lịch sử và HTML chi tiết vẫn 12.000; thêm lại vào giỏ bị chặn. |
| TC-08 | Ngày cố định 15/06/2060 có 2 COMPLETED 76.000/24.000 và 1 CANCELED 35.000: số đơn 2, doanh thu và HTML báo cáo 100.000; STAFF nhận 403, không thấy số tiền. |

TC-08 dùng fixture `OrderManagement` và thời gian lịch sử cố định để không phụ thuộc ngày chạy. Đây là dữ liệu kiểm thử, không thêm luồng hủy đơn hoặc đơn giả vào demo. Tên testcase trong XML Surefire là bằng chứng ánh xạ mã TC với kết quả; 8 ca này nằm trong tổng bộ test, không cộng lặp các lượt chạy.

## Mốc kiểm chứng ban đầu ngày 31/12/2026

- Hai ca `SystemIntegrationTest`: 2 đạt, 0 lỗi, 0 bỏ qua.
- Toàn bộ bản tích hợp: **79 ca đạt, 0 thất bại, 0 lỗi, 0 bỏ qua; BUILD SUCCESS**, gồm 64 ca trước đó, 13 ca danh mục/combo và 2 ca D04 mới.
- Đã chạy cả JUnit và Selenium, đóng gói executable JAR thành công. Không phát hiện lỗi nghiệp vụ cần sửa trong các kịch bản đã chạy.
- Để giữ ứng dụng đang chạy, lần kiểm chứng này dùng bản sao POM tạm tại gốc dự án, chỉ bổ sung `build.directory=${project.basedir}/target/d04-verification`, rồi chạy `mvn -o -B -ntp -f .d04-build.pom.xml clean verify`. Không thay dependency, mã nguồn hay cấu hình test; POM tạm đã được xóa sau khi chạy. `pom.xml` gốc không đổi.
- Minh chứng cục bộ: `target/d04-verify.log`, XML/TXT tại `target/d04-verification/surefire-reports/`, JAR tại `target/d04-verification/app-0.0.1-SNAPSHOT.jar`. Các artifact này không đưa vào Git; trên máy khác chạy lệnh chuẩn phía trên để tạo lại.

## Kết quả bổ sung Bảng 6.2 ngày 31/12/2026

- Chạy riêng `ReportAcceptanceTest`: **8/8 đạt**. TC-03 xác nhận thông báo lỗi API, chưa xác nhận hiển thị trên màn hình bán/nhập kho.
- Chạy lại toàn bộ: **87 ca đạt, 0 thất bại, 0 lỗi, 0 bỏ qua; BUILD SUCCESS**. Gồm 79 ca trước và 8 ca mới, có JUnit và Selenium; executable JAR đóng gói thành công.
- Lệnh kiểm chứng: `mvn -o -B -ntp -f .table62-build.pom.xml clean verify`. POM tạm chỉ đổi `build.directory` sang `target/table62-verification` để không ghi đè JAR người dùng đang chạy; đã xóa POM tạm, không đổi `pom.xml` gốc. Khi server cũ đã dừng, người nhận có thể chạy `mvn -B -ntp clean verify` theo cấu hình chuẩn.
- Minh chứng: `target/table62-verify.log`, `target/table62-verification/surefire-reports/TEST-vn.edu.oosd.beverageshop.ReportAcceptanceTest.xml` và các XML/TXT của toàn bộ suite. Log lỗi do TC-06 cố ý gây ra là dự kiến; kết luận dựa trên tổng kết Surefire, không chỉ tìm chữ ERROR trong log.
- Không sửa mã nghiệp vụ. Không phát hiện lỗi nghiệp vụ mới trong các ca bổ sung. Cảnh báo CDP của Selenium không làm test thất bại. Commit/CI của thay đổi mới cần ghi sau khi người dùng push.

## Giới hạn bàn giao

MockMvc kiểm tra qua controller/security/service/database, không phải kiểm thử mạng hay trình duyệt. Các test Selenium hiện có bổ sung kiểm tra giao diện tài khoản, lịch sử và doanh thu; chưa có màn hình bán hàng để kiểm thử trọn luồng bằng trình duyệt.

Kết quả H2 không thay thế việc kiểm chứng MySQL. D05 đã có trong `docs/D05-huong-dan-cai-dat-du-lieu-mau.md`. Bản Word cập nhật nằm ở `docs/Nhóm 5 - Báo cáo tổng kết - D04-D05.docx`; file gốc Downloads được giữ nguyên. Chưa xác nhận kết quả CI trên GitHub cho phần bổ sung TC-01–TC-08 chưa được push.
