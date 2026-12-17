package edu.khanh2002.chatapp.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SendMessageRequest {

    @NotNull(message = "roomId không được để trống")
    private Long roomId;

    /** Không còn dùng: server lấy người gửi từ JWT. Giữ lại để frontend cũ gửi kèm không lỗi. */
    private Long senderId;

    private String content;

    private String imageUrl;
}
