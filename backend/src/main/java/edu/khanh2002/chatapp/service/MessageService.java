package edu.khanh2002.chatapp.service;

import edu.khanh2002.chatapp.dto.MessageResponse;
import edu.khanh2002.chatapp.entity.BlockedUser;
import edu.khanh2002.chatapp.entity.ChatRoom;
import edu.khanh2002.chatapp.entity.Message;
import edu.khanh2002.chatapp.entity.RoomMember;
import edu.khanh2002.chatapp.entity.RoomMemberId;
import edu.khanh2002.chatapp.entity.User;
import edu.khanh2002.chatapp.repository.BlockedUserRepository;
import edu.khanh2002.chatapp.repository.ChatRoomRepository;
import edu.khanh2002.chatapp.repository.MessageRepository;
import edu.khanh2002.chatapp.repository.RoomMemberRepository;
import edu.khanh2002.chatapp.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@Service
@RequiredArgsConstructor
public class MessageService {

    private final MessageRepository messageRepository;
    private final ChatRoomRepository chatRoomRepository;
    private final UserRepository userRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final BlockedUserRepository blockedUserRepository;

    public MessageResponse sendMessage(Long roomId, Long senderId, String content) {
        return sendMessage(roomId, senderId, content, null);
    }

    public MessageResponse sendMessage(Long roomId, Long senderId, String content, String imageUrl) {

        ChatRoom room = chatRoomRepository.findById(roomId)
                .orElseThrow(() -> new RuntimeException("Room not found"));

        User sender = userRepository.findById(senderId)
                .orElseThrow(() -> new RuntimeException("Sender not found"));

        // Người gửi phải là thành viên phòng (kể cả đã ẩn phòng, để luồng khôi phục/gộp phòng vẫn chạy)
        requireMember(roomId, senderId);
        requireSafeMediaUrl(imageUrl);

        // Check block relationships
        List<RoomMember> members = roomMemberRepository.findByIdRoomId(roomId);
        for (RoomMember member : members) {
            Long memberId = member.getId().getUserId();
            if (memberId.equals(senderId)) continue;

            // Check if sender blocked this member OR member blocked sender
            if (blockedUserRepository.existsByBlockerIdAndBlockedId(senderId, memberId)
                    || blockedUserRepository.existsByBlockerIdAndBlockedId(memberId, senderId)) {
                throw new RuntimeException("Cannot send message: user blocked");
            }
        }

        Message message = Message.builder()
                .room(room)
                .sender(sender)
                .content(content)
                .imageUrl(imageUrl)
                .build();

        Message saved = messageRepository.save(message);

        // Phòng riêng 1-1: phòng mới tạo bị ẩn với người nhận (deleted=true) cho tới khi có tin.
        // Có tin mới thì hiện lại phòng cho người nhận, giống Messenger, để họ thấy cuộc trò chuyện.
        if (Boolean.TRUE.equals(room.getIsPrivate())) {
            for (RoomMember member : members) {
                if (!member.getId().getUserId().equals(senderId) && member.isDeleted()) {
                    member.setDeleted(false);
                    roomMemberRepository.save(member);
                }
            }
        }
        return toResponse(saved);
    }

    /** Lấy tin nhắn có kiểm tra quyền: chỉ thành viên phòng mới đọc được. */
    public List<MessageResponse> getMessagesForUser(Long roomId, Long userId, int size, Long lastId) {
        requireMember(roomId, userId);
        return getMessages(roomId, size, lastId);
    }

    /**
     * Phải là thành viên phòng. Người đã ẩn (xóa mềm) phòng chỉ còn quyền với phòng riêng 1-1,
     * vì frontend vẫn đọc/gửi qua phòng riêng đã ẩn khi gộp hai phòng giữa cùng hai người.
     */
    private void requireMember(Long roomId, Long userId) {
        RoomMember member = roomMemberRepository.findById(new RoomMemberId(roomId, userId))
                .orElseThrow(() -> new AccessDeniedException("Bạn không phải thành viên của phòng chat này"));
        boolean isPrivate = member.getRoom() != null && Boolean.TRUE.equals(member.getRoom().getIsPrivate());
        if (Boolean.TRUE.equals(member.isDeleted()) && !isPrivate) {
            throw new AccessDeniedException("Bạn đã rời hoặc ẩn phòng chat này");
        }
    }

    /** Chỉ nhận link ảnh/video an toàn; chặn javascript:, data:text/html... để tránh chèn mã độc. */
    private static void requireSafeMediaUrl(String url) {
        if (url == null || url.isBlank()) return;
        String u = url.trim().toLowerCase(java.util.Locale.ROOT);
        boolean ok = u.startsWith("https://") || u.startsWith("http://")
                || u.startsWith("/api/upload/files/")
                || u.startsWith("data:image/") || u.startsWith("data:video/");
        if (!ok || u.startsWith("data:image/svg")) {
            throw new IllegalArgumentException("Đường dẫn ảnh/video không hợp lệ");
        }
    }

    public List<MessageResponse> getMessages(Long roomId) {
        return messageRepository.findByRoom_IdOrderBySentTimeAsc(roomId)
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    public List<MessageResponse> getMessages(Long roomId, int size, Long lastId) {
        int limit = Math.max(1, Math.min(size, 200));
        Pageable pageable = PageRequest.of(0, limit);
        return messageRepository.findRecentByRoomId(roomId, lastId, pageable)
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    private MessageResponse toResponse(Message message) {
        return MessageResponse.builder()
                .id(message.getId())
                .roomId(message.getRoom() != null ? message.getRoom().getId() : null)
                .sender(MessageResponse.SenderInfo.builder()
                        .id(message.getSender() != null ? message.getSender().getId() : null)
                        .fullName(message.getSender() != null ? message.getSender().getFullName() : null)
                        .avatar(message.getSender() != null ? message.getSender().getAvatar() : null)
                        .build())
                .content(message.getContent())
                .imageUrl(message.getImageUrl())
                .sentTime(message.getSentTime() != null ? message.getSentTime().toString() : null)
                .build();
    }
}
