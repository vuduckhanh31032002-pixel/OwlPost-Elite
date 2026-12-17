# OwlPost Elite - đóng gói frontend + backend thành 1 image (deploy Render hoặc chạy Docker ở máy)
# Build:  docker build -t owlpost-elite .
# Chạy:   docker run -p 8081:8081 -e JWT_SECRET=... -e DB_HOST=host.docker.internal owlpost-elite

# ---------- Bước 1: build frontend React ----------
FROM node:22-alpine AS frontend
WORKDIR /fe
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
# Client ID Google là thông tin công khai (nằm trong JS gửi cho trình duyệt)
ARG VITE_GOOGLE_CLIENT_ID=771891603394-d6onjk0mr3vqqkb9u57lngnt18ma435u.apps.googleusercontent.com
ENV VITE_GOOGLE_CLIENT_ID=$VITE_GOOGLE_CLIENT_ID
# Không đặt VITE_BACKEND_ORIGIN: frontend gọi API cùng địa chỉ với trang
RUN npm run build

# ---------- Bước 2: build backend Spring Boot, nhét frontend vào static ----------
FROM maven:3.9-eclipse-temurin-17 AS backend
WORKDIR /be
COPY backend/pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY backend/src ./src
COPY --from=frontend /fe/dist ./src/main/resources/static
RUN mvn -q -B -DskipTests package

# ---------- Bước 3: image chạy, gọn, không chạy bằng root ----------
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app && mkdir uploads && chown app:app uploads
COPY --from=backend /be/target/*.jar app.jar
USER app
ENV SPRING_WEB_RESOURCES_ADD_MAPPINGS=true \
    SERVER_FORWARD_HEADERS_STRATEGY=framework \
    SPRING_JPA_SHOW_SQL=false
EXPOSE 8081
# Render free chỉ có 512 MB RAM
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-XX:+UseSerialGC", "-jar", "/app/app.jar"]
