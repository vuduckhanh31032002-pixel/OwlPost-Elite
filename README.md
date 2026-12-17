# 🦉 OwlPost Elite — Chat App

Ứng dụng nhắn tin trực tuyến (realtime) được xây dựng trong khuôn khổ **đồ án Web**.

- **Backend:** Spring Boot 3.5.10 · Java 17 · Spring Data JPA · Spring Security · Jakarta WebSocket · JWT (jjwt 0.12.6) · PostgreSQL
- **Frontend:** React 19 · Vite 7 · Axios

**Tính năng chính:** đăng ký / đăng nhập (kèm Google OAuth) · tìm kiếm người dùng không dấu · kết bạn · nhắn tin realtime 1–1 và nhóm · gửi ảnh / video · emoji · tạo nhóm và gửi lời mời · đổi tên / ảnh / nền nhóm · chặn người dùng · xóa / khôi phục cuộc trò chuyện · phân trang tin nhắn · giao diện sáng / tối.

---

## 🚀 Cài đặt database từ đầu

Project dùng **PostgreSQL**. Làm theo 6 bước dưới đây.

### Bước 1 — Cài PostgreSQL

Cài **PostgreSQL 16** (khuyến nghị) từ https://www.postgresql.org/download/windows/.

Sau khi cài, mở **psql** hoặc **pgAdmin**.

### Bước 2 — Tạo database `chatapp`

PostgreSQL không cho phép chạy `CREATE DATABASE` bên trong transaction, nên cần chạy lệnh này riêng, không chạy cả file:

```sql
CREATE DATABASE chatapp;
```

Hoặc bằng dòng lệnh:

```bash
psql -U postgres -c "CREATE DATABASE chatapp;"
```

> Nếu báo `database "chatapp" already exists` thì bỏ qua — database đã có sẵn.

### Bước 3 — Kết nối vào database `chatapp`

```bash
psql -U postgres -d chatapp
```

Hoặc trong pgAdmin: mở **Query Tool** rồi chọn database `chatapp`.

### Bước 4 — Chạy file `database-init.sql`

File này tạo **8 bảng**: `users`, `chatrooms`, `roommembers`, `messages`, `friends`, `friendrequests`, `groupinvites`, `blocked_users`.

```bash
psql -U postgres -d chatapp -f database-init.sql
```

> File dành cho database mới, chạy một lần. Nếu bảng đã tồn tại sẽ báo `relation already exists` — đây là bình thường.

### Bước 5 — Cấu hình username / password PostgreSQL

Mở `backend/src/main/resources/application.properties` và sửa cho khớp máy của bạn:

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/chatapp
spring.datasource.username=postgres
spring.datasource.password=<mật khẩu PostgreSQL của bạn>
```

Cách khuyến nghị hơn (không ghi mật khẩu vào code) — dùng **biến môi trường**:

| Biến | Mô tả |
|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/chatapp` |
| `SPRING_DATASOURCE_USERNAME` | `postgres` |
| `SPRING_DATASOURCE_PASSWORD` | Mật khẩu PostgreSQL của bạn |
| `SPRING_JPA_HIBERNATE_DDL_AUTO` | `update` |

Ngoài ra, backend còn cần đặt biến môi trường `JWT_SECRET` (khóa ký JWT). Không có biến này, ứng dụng sẽ không khởi động được.

### Bước 6 — Chạy Backend

```bash
cd backend
mvn spring-boot:run
```

Hibernate với `spring.jpa.hibernate.ddl-auto=update` sẽ kiểm tra và đồng bộ schema, chủ yếu bổ sung những gì còn thiếu; không nên xem đây là cơ chế sao lưu dữ liệu.

Backend chạy tại `http://localhost:8081`.

### Chạy Frontend

Mở terminal mới, chạy:

```bash
cd frontend
npm install
npm run dev
```

Frontend chạy tại `http://localhost:5173`.

Cấu hình địa chỉ backend trong `frontend/.env`:

```env
VITE_BACKEND_ORIGIN=http://localhost:8081
VITE_GOOGLE_CLIENT_ID=<client id Google OAuth nếu muốn dùng đăng nhập Google>
```

---

## 📄 Các file SQL trong project

| File | Mục đích |
|---|---|
| `database-init.sql` | **Script khởi tạo database** — dùng để dựng database từ đầu trên máy mới. |
| `database-postgres.sql` | **File tài liệu** — mô tả chi tiết cấu trúc 8 bảng, dành cho giáo viên xem. Không cần chạy. |
| `database.sql` | File SQL Server cũ, không dùng với project PostgreSQL hiện tại. |

### Về cơ chế đồng bộ schema

Project không sử dụng Flyway/Liquibase và không tự chạy file SQL khi khởi động.

Schema được Hibernate tạo và đồng bộ từ các file Entity nhờ cấu hình `ddl-auto=update`.

Vì vậy, `database-init.sql` là bước dựng sẵn database để thuận tiện. Nếu bỏ qua bước này và chạy backend, Hibernate vẫn có thể tự tạo các bảng theo cấu hình và các Entity hiện có.

---

## 🧪 Chạy test

```bash
cd backend
mvn test
```

---

## 🐳 Chạy bằng Docker và deploy lên Render

`Dockerfile` ở gốc project build frontend, nhét vào backend và tạo **một image duy nhất**: trang web, API và WebSocket chạy chung một địa chỉ.

```bash
docker build -t owlpost-elite .
docker run -p 8081:8081 -e JWT_SECRET=<chuỗi ngẫu nhiên ≥ 32 ký tự> \
  -e DB_HOST=host.docker.internal -e SPRING_DATASOURCE_PASSWORD=<mật khẩu PostgreSQL> \
  -e SPRING_SQL_INIT_MODE=always owlpost-elite
```

**Deploy lên Render** (miễn phí): `render.yaml` khai báo sẵn web service (Docker) và database PostgreSQL.

1. Đăng nhập https://render.com bằng GitHub.
2. **New → Blueprint** → chọn repo này → **Apply**. Render tự tạo database, tự sinh `JWT_SECRET` và build.
3. Thêm địa chỉ web Render (ví dụ `https://owlpost-elite.onrender.com`) vào **Authorized JavaScript origins** của OAuth client trên Google Cloud Console để đăng nhập Google chạy được.

Giới hạn bản miễn phí: web ngủ sau 15 phút không có người dùng (lần mở đầu chờ khoảng 1 phút); database miễn phí có hạn dùng.

**Lưu ảnh/video bằng Cloudinary:** ổ đĩa của container trên Render bị xoá mỗi lần web khởi động lại, nên khi có biến môi trường `CLOUDINARY_URL` (dạng `cloudinary://API_KEY:API_SECRET@CLOUD_NAME`, lấy ở Cloudinary Console → API Keys) backend sẽ gửi file lên Cloudinary và lưu link https vào tin nhắn. Trên Render: vào service `owlpost-elite` → Environment → thêm `CLOUDINARY_URL` → Save, rebuild and deploy. Không có biến này thì file vẫn lưu vào `backend/uploads` như khi chạy local. Gói miễn phí của Cloudinary nhận ảnh tối đa 10MB, video tối đa 100MB (app giới hạn 50MB).

---

## 📁 Cấu trúc project

```text
Chat-App-Web-OWLPOST ELITE/
├── backend/                    # Spring Boot (API REST + WebSocket)
│   └── src/main/java/edu/khanh2002/chatapp/
│       ├── config/             # Security, JWT, CORS, xử lý lỗi
│       ├── controller/         # REST controller
│       ├── service/            # Business logic
│       ├── repository/         # JPA repository
│       ├── entity/             # JPA entity
│       └── websocket/          # ChatSocket, UserSocket
├── frontend/                   # React + Vite
│   └── src/
│       ├── pages/              # Các trang giao diện
│       ├── layout/             # Bố cục giao diện chat
│       ├── components/         # Các thành phần giao diện
│       └── services/           # API và WebSocket
├── database-init.sql           # Script khởi tạo database
├── database-postgres.sql       # Tài liệu cấu trúc database
└── README.md                   # Tài liệu hướng dẫn dự án
```

---

## 👤 Tác giả

**Vũ Đức Khánh** — Đồ án môn học Phát triển Web
