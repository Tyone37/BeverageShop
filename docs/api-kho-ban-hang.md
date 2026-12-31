# API tồn kho và bán hàng

Các API ở cùng origin với ứng dụng, dùng cookie phiên đăng nhập Salespoint. Mọi yêu cầu thay đổi dữ liệu phải gửi CSRF token. Không nhận người bán/người nhập, đơn giá hoặc tổng tiền từ client. Các giá trị tiền trong DTO dùng VND; `lineTotal` và `total` do máy chủ tính.

Các API này đã được nối vào [giao diện nghiệp vụ](giao-dien-nghiep-vu.md): `/sales` cho chọn món/giỏ/thanh toán, `/inventory` cho tồn kho/nhập hàng/phiếu nhập. Các ví dụ console phía dưới vẫn dùng được để kiểm tra tích hợp.

| HTTP | Đường dẫn | Nội dung | Quyền |
| --- | --- | --- | --- |
| GET | `/api/csrf` | `{headerName, token}` cho phiên hiện tại | Đã đăng nhập |
| GET | `/api/sale-items` | Mặt hàng đang bán, đơn giá, thành phần combo, số lượng mẫu 1; đây là đầu nối chọn món cho quầy | MANAGER, STAFF |
| GET | `/api/inventory` | Tồn kho từng Beverage, sắp theo mã | MANAGER, STAFF |
| POST | `/api/inventory/receipts` | `{beverageId, quantity}`; trả phiếu nhập | MANAGER |
| GET | `/api/inventory/receipts?beverageId=...&page=0&size=20` | Lịch sử nhập của Beverage; `size` từ 1 đến 100 | MANAGER |
| GET | `/api/cart` | Các dòng và tổng tiền của giỏ trong phiên | MANAGER, STAFF |
| POST | `/api/cart/items` | `{itemId, quantity}`; cộng dồn số lượng nếu trùng | MANAGER, STAFF |
| PUT | `/api/cart/items/{itemId}` | `{quantity}`; đặt số lượng tuyệt đối | MANAGER, STAFF |
| DELETE | `/api/cart/items/{itemId}` | Xóa dòng khỏi giỏ | MANAGER, STAFF |
| POST | `/api/checkout/review` | Lập báo giá và lưu mã xác nhận, không trừ kho | MANAGER, STAFF |
| POST | `/api/checkout/confirm` | `{requestKey, quoteVersion}`; thanh toán tiền mặt mô phỏng | MANAGER, STAFF |
| POST | `/api/checkout/cancel` | `{requestKey, quoteVersion, reason}`; ghi nhận đơn OPEN → CANCELED trước thanh toán | MANAGER, STAFF, đúng chủ báo giá |
| POST | `/api/orders/{id}/cancel` | `{reason}`; hủy đơn OPEN đã lưu | STAFF: đơn của mình; MANAGER: mọi đơn |

`itemId` là ProductIdentifier trả từ `/api/sale-items`, khác mã kinh doanh như `DEMO-COCA330`. `beverageId` có cùng định danh ProductIdentifier nhưng chỉ nhận đồ uống lẻ. Số lượng là số nguyên từ 1 đến 2.147.483.647, đồng thời mọi phép cộng/nhân định lượng phải nằm trong phạm vi int. Để bỏ món phải dùng DELETE; không dùng số lượng 0 hoặc âm.

Thêm vào Cart chưa kiểm tra giữ hàng và không trừ kho. Tới confirm, hệ thống cộng dồn nhu cầu của tất cả hàng lẻ và combo, kiểm tra tồn rồi khóa từng bản ghi kho theo mã tăng dần; luôn đọc lại sau khi đợi khóa. Phát hiện thiếu hàng ở bất kỳ bước nào sẽ rollback mọi thay đổi của giao dịch.

## Báo giá và xác nhận

Review trả `requestKey`, `quoteVersion`, `lines`, `total`, `expiresAt`. `lines` chứa tên hàng, số lượng, đơn giá, thành tiền dòng và thành phần combo. Mã xác nhận được lưu trước giao dịch confirm, gắn người bán và hết hạn sau 30 phút; vì đã có bản ghi nên hai lần confirm đồng thời có thể khóa cùng một hàng CSDL.

Confirm chỉ nhận hai mã do review trả về. Máy chủ đọc lại danh mục và so sánh chính xác với nội dung báo giá được lưu; client không thể sửa tổng hay thành phần rồi yêu cầu máy chủ chấp nhận. Nếu giỏ, giá, tên hoặc thành phần thay đổi, trả HTTP 409:

```json
{
  "code": "QUOTE_CHANGED",
  "message": "Giỏ hàng, giá hoặc thành phần vừa thay đổi; cần xác nhận báo giá mới",
  "quote": {
    "requestKey": "mã-mới",
    "quoteVersion": "phiên-bản-mới",
    "lines": [],
    "total": 82000,
    "expiresAt": "thời-điểm-hết-hạn"
  }
}
```

Ví dụ trên rút gọn `lines`. UI phải hiển thị `quote` mới và chờ người bán xác nhận lại trước khi gửi hai mã mới. Báo giá hết hạn trả `QUOTE_EXPIRED` theo cùng cấu trúc. Giao dịch bị từ chối đã rollback trước khi controller tạo báo giá mới trong giao dịch riêng, nên mã mới thực sự tồn tại trong CSDL.

Thành công trả `{orderId, status: "COMPLETED", total, replayed: false}`. Gửi lại cùng mã/phiên bản, cùng người bán sẽ trả cùng đơn và `replayed: true`, kể cả Cart đã rỗng hoặc máy chủ vừa khởi động lại. Không tạo thêm đơn, không trừ thêm kho. Controller chỉ xóa Cart sau một confirm mới thành công; retry không xóa các món người bán đã thêm cho lần mua tiếp theo.

## Lỗi nghiệp vụ

| HTTP | Mã | Cách xử lý ở UI |
| --- | --- | --- |
| 400 | `INVALID_INPUT` | Sửa dữ liệu hoặc số lượng trước khi gửi lại |
| 403 | `ACCESS_DENIED` | Chức năng không thuộc quyền hoặc tài khoản bị khóa |
| 404 | `PRODUCT_NOT_FOUND`, `CART_ITEM_NOT_FOUND` | Cập nhật lại lựa chọn mặt hàng/giỏ |
| 409 | `EMPTY_CART` | Thêm món trước khi xem lại/thanh toán |
| 409 | `PRODUCT_INACTIVE` | Bỏ món hoặc combo có thành phần ngừng kinh doanh |
| 409 | `INSUFFICIENT_STOCK` | Hiển thị tên/mã, số cần và số hiện có; giữ giỏ để điều chỉnh |
| 409 | `QUOTE_CHANGED`, `QUOTE_EXPIRED` | Hiển thị báo giá mới và yêu cầu xác nhận lại |
| 409 | `INVALID_CHECKOUT` | Review lại để lấy mã hợp lệ |
| 409 | `INVENTORY_NOT_INITIALIZED` | Kiểm tra giao dịch tạo Beverage đã gọi initialize |
| 409 | `CONCURRENT_UPDATE` | Thử lại sau khi giao dịch khác hoàn tất |
| 409 | `PAYMENT_FAILED` | Thanh toán mô phỏng không thành công, giữ giỏ |
| 500 | `TRANSACTION_FAILED` | Giao dịch chưa được lưu trọn vẹn; giữ giỏ, kiểm tra log và thử lại |

CSRF không hợp lệ bị Spring Security từ chối bằng 403 trước controller. Phiên chưa đăng nhập được chuyển tới `/login` bằng cấu hình form login. Không tự động chốt lại đơn khi nhận `QUOTE_CHANGED`.

## Chạy thử trên trình duyệt

Chạy profile `demo` theo README, đăng nhập bằng `staff01`, mở `/api/sale-items`. Trong console của trình duyệt trên cùng origin, chạy lần lượt đoạn sau (số dư mẫu phải còn đủ):

```javascript
const csrf = await fetch('/api/csrf').then(response => response.json());
async function api(path, method = 'GET', data) {
  const response = await fetch('/api/' + path, {
    method,
    headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token },
    ...(data === undefined ? {} : { body: JSON.stringify(data) })
  });
  const result = await response.json();
  if (!response.ok) throw result;
  return result;
}
const items = await api('sale-items');
const combo = items.find(item => item.productName === 'Bộ giải khát');
const coke = items.find(item => item.productName === 'Coca-Cola 330 ml');
await api('cart/items', 'POST', { itemId: combo.itemId, quantity: 2 });
await api('cart/items', 'POST', { itemId: coke.itemId, quantity: 1 });
const quote = await api('checkout/review', 'POST');
console.log(quote.total); // 76000
const confirmation = { requestKey: quote.requestKey, quoteVersion: quote.quoteVersion };
console.log(await api('checkout/confirm', 'POST', confirmation));
console.log(await api('inventory')); // Coca: 15, Sprite: 13 nếu kho ban đầu là 20/15
console.log(await api('checkout/confirm', 'POST', confirmation)); // Cùng orderId, replayed: true
```

## Ghi chú tích hợp và dữ liệu

Trong mã Java, gọi `checkoutService.review(cart)` rồi `checkoutService.confirm(cart, requestKey, quoteVersion)` qua Spring bean để nhận transaction proxy. Không gọi bằng `new CheckoutService(...)` trong controller và không gắn `@Transactional` bao ngoài controller rồi xóa Cart trước khi commit. Không dùng `Cart.getPrice()` cho tổng giỏ rỗng vì Salespoint mặc định trả 0 EUR; lấy `CartSummary.total()`.

Đơn của ứng dụng là `BeverageOrder extends Order`; Product/Beverage/Combo vẫn do Catalog Salespoint quản lý, UniqueInventoryItem vẫn là bản ghi kho thật. Hai nhánh OPEN → PAID → COMPLETED và OPEN → CANCELED đều qua `OrderManagement`. Review chỉ lưu báo giá; chọn hủy tạo OPEN, snapshot rồi chuyển CANCELED nguyên tử. Không lưu đơn nháp kéo dài ngoài giao dịch. Chi tiết giao thức hủy, quyền và dấu vết ở [Hủy đơn OPEN](huy-don-open.md).

Các bảng mở rộng gồm `stock_receipt`, `combo_item`, `checkout_request`, `sale_line_snapshot`, `sold_component`. Theo chiến lược kế thừa mặc định SINGLE_TABLE của Salespoint, Beverage/Combo nằm chung bảng `product`; BeverageOrder nằm chung bảng `orders`. `sale_line_snapshot` có khóa ghép `(order_id,item_id)` và liên kết duy nhất tới OrderLine. `sold_component` có khóa ngoại ghép tới snapshot, unique theo `(order_id,item_id,beverage_code)`; mã/tên/định lượng được chụp lại và không đọc từ danh mục hiện tại khi hiển thị lịch sử.

`OrderQueryService` của Nguyên cần kiểm tra người bán/quyền MANAGER trước khi gọi `SaleLineSnapshotRepository.findByIdOrderId(orderId)`; không đưa repository snapshot trực tiếp ra một endpoint công khai. Cơ chế tự cập nhật tồn của Salespoint đã tắt toàn cục; mọi lần trừ kho phải qua `InventoryService.deduct(StockDemand)` trong transaction chốt đơn. Chưa có nghiệp vụ trả hàng/hoàn kho sau bán.
