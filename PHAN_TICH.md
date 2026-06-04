# BT3 - Phần 1: Phân tích kịch bản phức tạp (đa người dùng / tồn kho thay đổi)

## Kịch bản

1. **Người dùng A** thêm sản phẩm **X**, số lượng **5** vào giỏ → tồn kho đủ (ví dụ còn 10).
2. **Người dùng B** mua **3** sản phẩm X → tồn kho còn **7** (đã persist qua `ProductRepository`).
3. **Người dùng A** cập nhật số lượng X trong giỏ lên **7** → vẫn đúng biên (7 ≤ 7).
4. Nếu A cập nhật lên **8** → yêu cầu vượt tồn kho **hiện tại**, không phải tồn kho lúc A thêm vào giỏ.

## Điểm lỗi tiềm ẩn trong `ShoppingCartService`

| Rủi ro | Mô tả | Hậu quả nếu không xử lý |
|--------|--------|-------------------------|
| **Tồn kho “đóng băng”** | Lưu `stock` vào `CartItem` lúc thêm giỏ, không đọc lại `Product` khi `update` | Cho phép đặt 8 sp khi thực tế chỉ còn 7 → overselling |
| **Không kiểm tra tồn kho khi update** | Chỉ validate lúc `add`, bỏ qua `updateProductQuantity` | A tăng 5 → 10 trong giỏ dù tồn chỉ còn 7 |
| **Giá cũ trong giỏ** | `unitPrice` cố định từ lúc thêm, không cập nhật theo `product.getPrice()` | Thanh toán sai khi giá niêm yết đổi |
| **Số lượng ≤ 0** | Cho phép 0 hoặc âm khi cập nhật | Vi phạm quy tắc “số nguyên dương” |
| **Sản phẩm đã xóa** | `findById` empty khi remove/update → NPE hoặc 500 | UX kém; giỏ “kẹt” item ma |
| **Giỏ chưa tồn tại** | `findByUserId` empty mà không tạo giỏ mới khi add | Không thêm được hàng cho user mới |
| **Không `save` giỏ** | Chỉ sửa object trong memory | Mất cập nhật khi nhiều instance / restart |
| **Cộng dồn sai khi add trùng SP** | Thêm 5 rồi thêm 3 không kiểm tra tổng 8 với tồn | Vượt tồn qua nhiều lần add nhỏ |

## Ngoại lệ / hành vi mong muốn

- `updateProductQuantity` khi `newQuantity > product.getStockQuantity()` → `IllegalArgumentException` (hoặc exception nghiệp vụ tương đương), **không** gọi `cartRepository.save`.
- `removeProductFromCart` khi sản phẩm đã xóa khỏi catalog → vẫn xóa dòng khỏi giỏ, `save` giỏ (idempotent, không crash).
- Mọi thao tác thành công phải `verify(cartRepository).save(...)` với `CartItem` đúng số lượng và **giá hiện hành**.

## Kết luận

Kịch bản A/B chứng minh giỏ hàng là **dữ liệu theo user** còn tồn kho là **dữ liệu toàn cục, thay đổi theo thời gian**. Service phải **đọc lại Product** mỗi lần add/update và so sánh với tồn **tại thời điểm gọi API**, không tin vào trạng thái lịch sử trong giỏ.
