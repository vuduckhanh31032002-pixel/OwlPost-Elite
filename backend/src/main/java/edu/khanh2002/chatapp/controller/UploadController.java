package edu.khanh2002.chatapp.controller;

import lombok.RequiredArgsConstructor;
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

    @Value("${file.upload-dir:./uploads}")
    private String uploadDir;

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

            Path uploadPath = Paths.get(uploadDir).toAbsolutePath().normalize();
            Files.createDirectories(uploadPath);

            String originalFilename = StringUtils.cleanPath(
                    file.getOriginalFilename() == null ? "" : file.getOriginalFilename());
            String extension = extensionOf(originalFilename);
            if (!ALLOWED_TYPES.containsKey(extension)) {
                return ResponseEntity.badRequest().body(Map.of("error", "Định dạng file không được hỗ trợ"));
            }
            if (!matchesMagicBytes(file, extension)) {
                return ResponseEntity.badRequest().body(Map.of("error", "Nội dung file không khớp định dạng ảnh/video"));
            }
            String storedFilename = UUID.randomUUID() + extension;
            Path targetPath = uploadPath.resolve(storedFilename);

            Files.copy(file.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);

            String fileUrl = ServletUriComponentsBuilder.fromCurrentContextPath()
                    .path("/api/upload/files/")
                    .path(storedFilename)
                    .toUriString();

            Map<String, Object> response = new HashMap<>();
            response.put("url", fileUrl);
            response.put("filename", originalFilename);
            response.put("contentType", ALLOWED_TYPES.get(extension));
            response.put("size", file.getSize());

            return ResponseEntity.ok(response);

        } catch (IOException e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().body(Map.of("error", "Lỗi lưu file: " + e.getMessage()));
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