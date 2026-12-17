package edu.khanh2002.chatapp.controller;

import edu.khanh2002.chatapp.config.AuthUtil;
import edu.khanh2002.chatapp.dto.AuthResponse;
import edu.khanh2002.chatapp.dto.GoogleLoginRequest;
import edu.khanh2002.chatapp.dto.LoginRequest;
import edu.khanh2002.chatapp.dto.RegisterRequest;
import edu.khanh2002.chatapp.dto.UserSearchResponse;
import edu.khanh2002.chatapp.entity.User;
import edu.khanh2002.chatapp.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @PostMapping("/register")
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        User user = new User();
        user.setEmail(request.getEmail());
        user.setPassword(request.getPassword());
        user.setFullName(request.getFullName());
        user.setUsername(request.getUsername());
        return userService.register(user);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return userService.login(
                request.getEmail(),
                request.getPassword()
        );
    }

    @PostMapping("/google-login")
    public AuthResponse googleLogin(@Valid @RequestBody GoogleLoginRequest request) {
        return userService.loginWithGoogle(request.getIdToken());
    }

    // Bảo mật: ID người dùng luôn lấy từ JWT (AuthUtil), không tin ID client gửi lên.
    // Frontend cũ vẫn gửi kèm currentUserId, blockerId, userId trên query: Spring tự bỏ qua tham số thừa.

    @GetMapping("/search")
    public List<UserSearchResponse> searchUsers(@RequestParam String keyword) {
        return userService.search(keyword, AuthUtil.getCurrentUserId());
    }

    @PutMapping("/{id}")
    public User updateUser(
            @PathVariable Long id,
            @RequestBody User updatedUser
    ) {
        requireSelf(id);
        return userService.updateUser(id, updatedUser);
    }

    @PostMapping("/block")
    public String blockUser(@RequestParam Long blockedId) {
        userService.blockUser(AuthUtil.getCurrentUserId(), blockedId);
        return "User blocked";
    }

    @DeleteMapping("/block")
    public String unblockUser(@RequestParam Long blockedId) {
        userService.unblockUser(AuthUtil.getCurrentUserId(), blockedId);
        return "User unblocked";
    }

    @GetMapping("/block-status")
    public java.util.Map<String, Boolean> getBlockStatus(@RequestParam Long otherUserId) {
        return userService.getBlockStatus(AuthUtil.getCurrentUserId(), otherUserId);
    }

    @GetMapping("/blocked/{userId}")
    public java.util.List<edu.khanh2002.chatapp.dto.FriendResponse> getBlockedUsers(@PathVariable Long userId) {
        requireSelf(userId);
        return userService.getBlockedUsers(userId);
    }

    private void requireSelf(Long userId) {
        if (!AuthUtil.getCurrentUserId().equals(userId)) {
            throw new AccessDeniedException("Không có quyền thao tác trên tài khoản người khác");
        }
    }
}
