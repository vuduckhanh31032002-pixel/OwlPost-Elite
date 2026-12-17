-- Chỉ chạy khi đặt spring.sql.init.mode=always (Render, Docker). Chạy ở máy như cũ thì bỏ qua.
-- Cần cho tìm kiếm người dùng không dấu (UserRepository.searchUsers dùng unaccent).
CREATE EXTENSION IF NOT EXISTS unaccent;
