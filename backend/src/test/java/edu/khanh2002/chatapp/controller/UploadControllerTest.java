package edu.khanh2002.chatapp.controller;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class UploadControllerTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
    private static final byte[] MP4 = {0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'};

    @TempDir
    Path tmp;

    private UploadController controller(Cloudinary cloudinary) {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        UploadController c = new UploadController();
        ReflectionTestUtils.setField(c, "uploadDir", tmp.toString());
        ReflectionTestUtils.setField(c, "cloudinaryFolder", "owlpost");
        ReflectionTestUtils.setField(c, "cloudinary", cloudinary);
        return c;
    }

    private Cloudinary fakeCloudinary(Uploader uploader) {
        Cloudinary cloudinary = mock(Cloudinary.class);
        when(cloudinary.uploader()).thenReturn(uploader);
        return cloudinary;
    }

    @Test
    void khongCoCloudinary_LuuVaoODia() throws Exception {
        var res = controller(null).uploadFile(new MockMultipartFile("file", "a.png", "image/png", PNG));
        assertEquals(200, res.getStatusCode().value());
        String url = (String) res.getBody().get("url");
        assertTrue(url.contains("/api/upload/files/"), url);
        try (var files = Files.list(tmp)) {
            assertEquals(1, files.count());
        }
    }

    @Test
    void coCloudinary_AnhGuiLenVaTraVeLinkHttps() throws Exception {
        Uploader uploader = mock(Uploader.class);
        when(uploader.upload(any(File.class), any(Map.class)))
                .thenReturn(Map.of("secure_url", "https://res.cloudinary.com/demo/image/upload/owlpost/x.png"));

        var res = controller(fakeCloudinary(uploader)).uploadFile(new MockMultipartFile("file", "a.png", "image/png", PNG));

        assertEquals(200, res.getStatusCode().value());
        assertEquals("https://res.cloudinary.com/demo/image/upload/owlpost/x.png", res.getBody().get("url"));
        verify(uploader).upload(any(File.class), argThat(m -> "image".equals(m.get("resource_type")) && "owlpost".equals(m.get("folder"))));
        try (var files = Files.list(tmp)) {
            assertEquals(0, files.count(), "không được ghi file ra ổ đĩa khi dùng Cloudinary");
        }
    }

    @Test
    void coCloudinary_VideoDungResourceTypeVideo() throws Exception {
        Uploader uploader = mock(Uploader.class);
        when(uploader.upload(any(File.class), any(Map.class)))
                .thenReturn(Map.of("secure_url", "https://res.cloudinary.com/demo/video/upload/owlpost/x.mp4"));

        var res = controller(fakeCloudinary(uploader)).uploadFile(new MockMultipartFile("file", "a.mp4", "video/mp4", MP4));

        assertEquals(200, res.getStatusCode().value());
        verify(uploader).upload(any(File.class), argThat(m -> "video".equals(m.get("resource_type"))));
    }

    @Test
    void coCloudinary_FileGiaMaoVanBiChanTruocKhiGui() throws Exception {
        Uploader uploader = mock(Uploader.class);
        var res = controller(fakeCloudinary(uploader))
                .uploadFile(new MockMultipartFile("file", "a.png", "image/png", "<html>hack</html>".getBytes()));
        assertEquals(400, res.getStatusCode().value());
        verifyNoInteractions(uploader);
    }

    @Test
    void coCloudinary_AnhQua10MBBiTuChoi() throws Exception {
        Uploader uploader = mock(Uploader.class);
        byte[] big = new byte[10 * 1024 * 1024 + 1];
        System.arraycopy(PNG, 0, big, 0, PNG.length);
        var res = controller(fakeCloudinary(uploader)).uploadFile(new MockMultipartFile("file", "a.png", "image/png", big));
        assertEquals(400, res.getStatusCode().value());
        verifyNoInteractions(uploader);
    }

    @Test
    void khoaCloudinaryDung_TaoDuoc() {
        Cloudinary c = UploadController.createCloudinary(" cloudinary://123456:abc-DEF_9@democloud ");
        assertNotNull(c);
        assertEquals("democloud", c.config.cloudName);
        assertTrue(c.config.secure);
    }

    @Test
    void khoaCloudinarySai_KhongLamDungWebMaQuayVeODia() {
        String[] sai = {
                "cloudinary://<your_api_key>:<your_api_secret>@democloud",      // dán dòng mẫu
                "cloudinary://123456:<API Secret của sếp abc>@democloud",       // còn chữ mẫu, có dấu cách
                "CLOUDINARY_URL=cloudinary://123456:abc@democloud",              // dán cả tên biến
                "cloudinary://123456:abc",                                        // thiếu cloud name
                "cloudinary://123456@democloud",                                  // thiếu secret
                "https://res.cloudinary.com/democloud",                           // nhầm link
        };
        for (String s : sai) {
            assertNull(UploadController.createCloudinary(s), s);
        }
        assertNull(UploadController.createCloudinary(""));
        assertNull(UploadController.createCloudinary(null));
    }

    @Test
    void cloudinaryLoi_Tra500KhongLoChiTiet() throws Exception {
        Uploader uploader = mock(Uploader.class);
        when(uploader.upload(any(File.class), any(Map.class))).thenThrow(new java.io.IOException("Invalid api_key abc"));
        var res = controller(fakeCloudinary(uploader)).uploadFile(new MockMultipartFile("file", "a.png", "image/png", PNG));
        assertEquals(500, res.getStatusCode().value());
        assertFalse(res.getBody().toString().contains("api_key"));
    }
}
