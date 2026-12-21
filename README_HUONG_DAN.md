# Hướng dẫn tạo file APK và cài lên điện thoại Android

Dự án này là ứng dụng Android gốc (**Kotlin + AccessibilityService + Nút bong bóng đè màn hình**) được cấu hình sẵn cho ứng dụng **Post247 (Đóng chuyến thư)** (`com.post247.m247postman`).

## Thông số đã được điền sẵn từ bản web
- **Package ứng dụng giao hàng:** `com.post247.m247postman`
- **Quy tắc sinh mã:** Mã chính → `mã chính/2` → `mã chính/3` ...
- **Độ trễ sau khi điền mã:** `350 ms`
- **Độ trễ sau khi bấm nút +:** `500 ms`
- **Tọa độ nút dấu + dự phòng:** `92.6%, 13.1%`
- **Tọa độ ô nhập mã dự phòng:** `45.0%, 13.1%`

---

## Cách 1: Build APK miễn phí trên GitHub (không cần máy tính mạnh)
1. Giải nén file `.zip` này.
2. Tạo 1 repository mới trên [GitHub](https://github.com/new) và tải toàn bộ thư mục/tệp bên trong lên.
3. Mở tab **Actions** trên GitHub → chọn **Build Android APK** → bấm **Run workflow**.
4. Chờ ~2 phút, tải về file `Post247AutoHelper-debug-apk` → giải nén lấy `app-debug.apk` và cài vào điện thoại Android.

## Cách 2: Mở bằng Android Studio
1. Mở Android Studio → chọn **Open** → trỏ tới thư mục vừa giải nén.
2. Chờ Gradle đồng bộ xong.
3. Chọn menu **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

---

## Cấp quyền trên điện thoại Android (chỉ làm 1 lần)
1. Mở app **Post247 Auto**.
2. Bấm **Bật Bong bóng** → cho phép *"Hiển thị trên ứng dụng khác"*.
3. Bấm **Bật Hỗ trợ tiếp cận** → tìm **Post247 Auto - Hỗ trợ nhập mã kiện** → gạt **Bật**.
4. Nếu trên một số dòng máy Xiaomi / Oppo / Vivo báo hạn chế quyền, vào **Thông tin ứng dụng → dấu 3 chấm → Cho phép cài đặt bị hạn chế**.

## Cách sử dụng thực tế
1. Nhập **Mã vận đơn chính** và **Tổng số kiện**.
2. Bấm **Bắt đầu chạy & thu nhỏ ứng dụng**.
3. Ứng dụng sẽ tự chuyển sang app giao hàng, hiện **nút bong bóng màu xanh (kèm nút ■ màu đỏ)** để bạn kéo tới vị trí thuận tiện và dừng ngay bất cứ lúc nào.
4. Nếu nút `+` lệch vị trí trên màn hình máy bạn, bấm **"Căn chỉnh tâm nút + trên màn hình"**, kéo vòng tròn đỏ vào đúng giữa dấu `+`, rồi chạm 1 lần để lưu!
