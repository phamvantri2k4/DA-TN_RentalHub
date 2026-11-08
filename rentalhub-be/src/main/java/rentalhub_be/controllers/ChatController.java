package rentalhub_be.controllers;

import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.chat.ConversationResponse;
import rentalhub_be.dto.chat.CreateConversationRequest;
import rentalhub_be.dto.chat.MessageResponse;
import rentalhub_be.dto.chat.SendMessageRequest;
import rentalhub_be.services.ChatService;

/**
 * Chat giữa người thuê và chủ trọ quanh một tin đăng. Cả hai phía đều vào
 * được /api/chat; quyền chi tiết (mở hội thoại, tham gia, gửi tin) do service kiểm tra.
 */
@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    /** Người thuê mở (hoặc mở lại) hội thoại cho một tin đăng. */
    @PostMapping("/conversations")
    @PreAuthorize("hasRole('RENTER')")
    public ResponseEntity<SuccessResponse<ConversationResponse>> createConversation(
            Authentication authentication,
            @Valid @RequestBody CreateConversationRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        ConversationResponse result = chatService.createOrGetConversation(principal, request);
        return ResponseEntity.ok(SuccessResponse.ok("Mở hội thoại thành công", result));
    }

    /** Danh sách hội thoại của người gọi (mới hoạt động trước). */
    @GetMapping("/conversations")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<PageResponse<ConversationResponse>>> getConversations(
            Authentication authentication,
            @PageableDefault(size = 20) Pageable pageable) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PageResponse<ConversationResponse> result = chatService.getConversations(principal, pageable);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy danh sách hội thoại thành công", result));
    }

    /** Lịch sử tin nhắn của một hội thoại (mới nhất trước). */
    @GetMapping("/conversations/{id}/messages")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<PageResponse<MessageResponse>>> getMessages(
            Authentication authentication,
            @PathVariable Long id,
            @PageableDefault(size = 20) Pageable pageable) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PageResponse<MessageResponse> result = chatService.getMessages(principal, id, pageable);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy lịch sử tin nhắn thành công", result));
    }

    /** Gửi một tin nhắn vào hội thoại. */
    @PostMapping("/conversations/{id}/messages")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<MessageResponse>> sendMessage(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody SendMessageRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        MessageResponse result = chatService.sendMessage(principal, id, request);
        return ResponseEntity.ok(SuccessResponse.ok("Gửi tin nhắn thành công", result));
    }

    /** Đánh dấu hội thoại đã đọc cho phía của người gọi. */
    @PatchMapping("/conversations/{id}/read")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<ConversationResponse>> markRead(
            Authentication authentication,
            @PathVariable Long id) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        ConversationResponse result = chatService.markConversationRead(principal, id);
        return ResponseEntity.ok(SuccessResponse.ok("Đánh dấu đã đọc thành công", result));
    }

    /** Tổng số tin nhắn chưa đọc của người gọi trên mọi hội thoại — badge menu. */
    @GetMapping("/unread-count")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<Long>> getUnreadCount(
            Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        long result = chatService.getUnreadCount(principal);
        return ResponseEntity.ok(SuccessResponse.ok("Lấy số tin nhắn chưa đọc thành công", result));
    }
}
