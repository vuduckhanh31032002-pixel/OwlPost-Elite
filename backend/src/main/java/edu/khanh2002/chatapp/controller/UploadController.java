package edu.khanh2002.chatapp.controller;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/upload")
@RequiredArgsConstructor
public class UploadController {

    private static final Logger log = LoggerFactory.getLogger(UploadController.class);

    @Value("${file.upload-dir:./uploads}")
    private String uploadDir;

    @Value("${cloudinary.url:}")
    private String cloudinaryUrl;

    @Value("${cloudinary.folder:owlpost}")
    private String cloudinaryFolder;

    /** null = chưa cấu hình Cloudinary, lưu file vào ổ đĩa như cũ. */
    private Cloudinary cloudinary;

    @PostConstruct
    void initStorage() {
        cloudinary = createCloudinary(cloudinaryUrl);
        if (cloudinary != null) {
            log.info("Lưu file tải lên bằng Cloudinary (cloud: {})", cloudinary.config.cloudName);
        } else {
            log.info("Lưu file tải lên vào ổ đĩa: {}", uploadDir);
        }
    }

    /**
     * Đọc CLOUDINARY_URL. Sai định dạng thì ghi log rồi trả null (lưu ổ đĩa) thay vì làm web dừng hẳn.
     * Không bao giờ in giá trị ra log vì trong đó có API secret.
     */
    static Cloudinary createCloudinary(String url) {
        if (!StringUtils.hasText(url)) return null;
        String value = url.trim();
        String problem = null;
        if (!value.startsWith("cloudinary://")) {
            problem = "phải bắt đầu bằng cloudinary://";
        } else if (value.contains("<") || value.contains(">") || value.chars().anyMatch(Character::isWhitespace)) {
            problem = "còn dấu < > hoặc dấu cách (đang dán dòng mẫu?)";
        } else if (!value.matches("cloudinary://[^:@/]+:[^:@/]+@[^:@/]+")) {
            problem = "phải có dạng cloudinary://API_KEY:API_SECRET@CLOUD_NAME";
        }
        if (problem == null) {
            try {
                Cloudinary c = new Cloudinary(value);
                c.config.secure = true;
                if (StringUtils.hasText(c.config.cloudName) && StringUtils.hasText(c.config.apiKey)
                        && StringUtils.hasText(c.config.apiSecret)) {
                    return c;
                }
                problem = "thiếu cloud name, API key hoặc API secret";
            } catch (RuntimeException e) {
                problem = "không đọc được (" + e.getClass().getSimpleName() + ")";
            }
        }
        log.error("CLOUDINARY_URL sai: {}. Tạm lưu file tải lên vào ổ đĩa, ảnh sẽ mất khi web khởi động lại.", problem);
        return null;
    }

    // Chỉ nhận đuôi ảnh/video an toàn. Không nhận .svg/.html vì trình duyệt có thể chạy mã trong đó.
    // Loại file trả về lấy từ danh sách này, không tin Content-Type do client khai.
    private static final Map<String, String> ALLOWED_TYPES = Map.ofEntries(
            Map.entry(".jpg", "image/jpeg"),
            Map.entry(".jpeg", "image/jpeg"),
            Map.entry(".png", "image/png"),
            Map.entry(".gif", "image/gif"),
            Map.entry(".webp", "image/webp"),
            Map.entry(".bmp", "image/bmp"),
            Map.entry(".mp4", "video/mp4"),
            Map.entry(".webm", "video/webm"),
            Map.entry(".ogg", "video/ogg"),
            Map.entry(".mov", "video/quicktime"),
            Map.entry(".mkv", "video/x-matroska")
    );

    /** Đọc vài byte đầu để chắc file đúng là ảnh/video, không phải HTML hay file chạy đổi đuôi. */
    private static boolean matchesMagicBytes(MultipartFile file, String extension) throws IOException {
        byte[] h = new byte[12];
        int n;
        try (var in = file.getInputStream()) {
            n = in.readNBytes(h, 0, h.length);
        }
        if (n < 4) return false;
        String ascii = new String(h, 0, n, java.nio.charset.StandardCharsets.ISO_8859_1);
        return switch (extension) {
            case ".jpg", ".jpeg" -> (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF;
            case ".png" -> (h[0] & 0xFF) == 0x89 && ascii.startsWith("PNG", 1);
            case ".gif" -> ascii.startsWith("GIF8");
            case ".webp" -> n >= 12 && ascii.startsWith("RIFF") && ascii.startsWith("WEBP", 8);
            case ".bmp" -> ascii.startsWith("BM");
            case ".mp4", ".mov" -> n >= 8 && ascii.startsWith("ftyp", 4);
            case ".webm", ".mkv" -> (h[0] & 0xFF) == 0x1A && (h[1] & 0xFF) == 0x45 && (h[2] & 0xFF) == 0xDF && (h[3] & 0xFF) == 0xA3;
            case ".ogg" -> ascii.startsWith("OggS");
            default -> false;
        };
    }

    private static String extensionOf(String filename) {
        if (filename == null) return "";
        int dotIndex = filename.lastIndexOf('.');
        return dotIndex > 0 ? filename.substring(dotIndex).toLowerCase(Locale.ROOT) : "";
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> uploadFile(@RequestParam("file") MultipartFile file) {
        try {
            if (file.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "File rỗng"));
            }

            String contentType = file.getContentType();
            if (contentType == null || (!contentType.startsWith("image/") && !contentType.startsWith("video/"))) {
                return ResponseEntity.badRequest().body(Map.of("error", "Chỉ hỗ trợ ảnh hoặc video"));
            }

            long maxSize = 50 * 1024 * 1024;
            if (file.getSize() > maxSize) {
                return ResponseEntity.badRequest().body(Map.of("error", "File quá lớn (tối đa 50MB)"));
            }

            String originalFilename = StringUtils.cleanPath(
                    file.getOriginalFilename() == null ? "" : file.getOriginalFilename());
            String extension = extensionOf(originalFilename);
            if (!ALLOWED_TYPES.containsKey(extension)) {
                return ResponseEntity.badRequest().body(Map.of("error", "Định dạng file không được hỗ trợ"));
            }
            if (!matchesMagicBytes(file, extension)) {
                return ResponseEntity.badRequest().body(Map.of("error", "Nội dung file không khớp định dạng ảnh/video"));
            }
            boolean isVideo = ALLOWED_TYPES.get(extension).startsWith("video/");
            // Gói miễn phí của Cloudinary chỉ nhận ảnh tối đa 10MB
            if (cloudinary != null && !isVideo && file.getSize() > 10L * 1024 * 1024) {
                return ResponseEntity.badRequest().body(Map.of("error", "Ảnh quá lớn (tối đa 10MB)"));
            }
            String storedName = UUID.randomUUID().toString();
            String fileUrl = cloudinary != null
                    ? uploadToCloudinary(file, storedName, isVideo)
                    : saveToDisk(file, storedName + extension);

            Map<String, Object> response = new HashMap<>();
            response.put("url", fileUrl);
            response.put("filename", originalFilename);
            response.put("contentType", ALLOWED_TYPES.get(extension));
            response.put("size", file.getSize());

            return ResponseEntity.ok(response);

        } catch (IOException e) {
            log.error("Lỗi lưu file tải lên", e);
            return ResponseEntity.internalServerError().body(Map.of("error", "Lỗi lưu file, thử lại sau"));
        }
    }

    /** Lưu vào thư mục trên máy, trả về link /api/upload/files/... (dùng khi chạy local, không có Cloudinary). */
    private String saveToDisk(MultipartFile file, String storedFilename) throws IOException {
        Path uploadPath = Paths.get(uploadDir).toAbsolutePath().normalize();
        Files.createDirectories(uploadPath);
        try (var in = file.getInputStream()) {
            Files.copy(in, uploadPath.resolve(storedFilename), StandardCopyOption.REPLACE_EXISTING);
        }
        return ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/upload/files/")
                .path(storedFilename)
                .toUriString();
    }

    /** Gửi file lên Cloudinary (file đã qua kiểm tra đuôi + byte đầu ở trên), trả về link https của Cloudinary. */
    private String uploadToCloudinary(MultipartFile file, String publicId, boolean isVideo) throws IOException {
        Path tmp = Files.createTempFile("owlpost-", ".upload");
        try {
            file.transferTo(tmp);
            Map<?, ?> result = cloudinary.uploader().upload(tmp.toFile(), ObjectUtils.asMap(
                    "resource_type", isVideo ? "video" : "image",
                    "folder", cloudinaryFolder,
                    "public_id", publicId,
                    "overwrite", false));
            Object url = result.get("secure_url");
            if (url == null) throw new IOException("Cloudinary không trả về secure_url");
            return url.toString();
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    @GetMapping("/files/{filename:.+}")
    public ResponseEntity<Resource> serveFile(@PathVariable String filename) {
        try {
            Path uploadPath = Paths.get(uploadDir).toAbsolutePath().normalize();
            Path filePath = uploadPath.resolve(filename).normalize();

            if (!filePath.startsWith(uploadPath)) {
                return ResponseEntity.badRequest().build();
            }

            Resource resource = new UrlResource(filePath.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                return ResponseEntity.notFound().build();
            }

            String contentType = ALLOWED_TYPES.get(extensionOf(filePath.getFileName().toString()));
            if (contentType == null) {
                return ResponseEntity.notFound().build();
            }

            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(contentType))
                    .header("X-Content-Type-Options", "nosniff")
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + resource.getFilename() + "\"")
                    .body(resource);

        } catch (MalformedURLException e) {
            return ResponseEntity.badRequest().build();
        }
    }
}