package rentalhub_be.controllers;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.ai.dto.AiRoomSearchRequest;
import rentalhub_be.ai.dto.AiRoomSearchResponse;
import rentalhub_be.ai.dto.AiSearchOptionsResponse;
import rentalhub_be.ai.dto.AiSearchConversationHistory;
import rentalhub_be.ai.dto.AiSearchConversationSummary;
import rentalhub_be.ai.index.PostSearchDocumentService;
import rentalhub_be.ai.search.AiRoomSearchService;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.config.AuthPrincipal;

/**
 * API cho chatbot AI tìm phòng (tách biệt hoàn toàn với chat chủ trọ–người thuê).
 *
 * <ul>
 *   <li>{@code POST /api/ai/room-search} — tìm phòng bằng câu ngôn ngữ tự nhiên.</li>
 *   <li>{@code GET  /api/ai/room-search/options} — tiện ích thật, kiểu sắp xếp, câu mẫu.</li>
 *   <li>{@code POST /api/ai/room-search/reindex} — (ADMIN) tái tạo chỉ mục embedding.</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/ai/room-search")
public class AiSearchController {

    private final AiRoomSearchService aiRoomSearchService;
    private final PostSearchDocumentService postSearchDocumentService;

    public AiSearchController(AiRoomSearchService aiRoomSearchService,
            PostSearchDocumentService postSearchDocumentService) {
        this.aiRoomSearchService = aiRoomSearchService;
        this.postSearchDocumentService = postSearchDocumentService;
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<AiRoomSearchResponse>> search(
            Authentication authentication,
            @Valid @RequestBody AiRoomSearchRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        AiRoomSearchResponse result = aiRoomSearchService.search(principal.userId(), request);
        return ResponseEntity.ok(SuccessResponse.ok("Tìm phòng bằng AI thành công", result));
    }

    @GetMapping("/options")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<AiSearchOptionsResponse>> options() {
        return ResponseEntity.ok(
                SuccessResponse.ok("Lấy tuỳ chọn tìm kiếm AI thành công", aiRoomSearchService.options()));
    }

    @GetMapping("/history")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<PageResponse<AiSearchConversationSummary>>> history(
            Authentication authentication, @PageableDefault(size = 30) Pageable pageable) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        PageResponse<AiSearchConversationSummary> result = aiRoomSearchService.history(
                principal.userId(), pageable.getPageNumber(), pageable.getPageSize());
        return ResponseEntity.ok(SuccessResponse.ok("Lấy lịch sử tìm phòng AI thành công", result));
    }

    @GetMapping("/history/{conversationId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<AiSearchConversationHistory>> history(
            Authentication authentication, @PathVariable Long conversationId) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        AiSearchConversationHistory result = aiRoomSearchService.history(principal.userId(), conversationId);
        return ResponseEntity.ok(SuccessResponse.ok("Mở lại hội thoại AI thành công", result));
    }

    @DeleteMapping("/history")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SuccessResponse<Void>> deleteHistory(Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        aiRoomSearchService.deleteHistory(principal.userId());
        return ResponseEntity.ok(SuccessResponse.ok("Đã xoá lịch sử tìm phòng AI", null));
    }

    @PostMapping("/reindex")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<Integer>> reindex() {
        int indexed = postSearchDocumentService.reindexAll();
        return ResponseEntity.ok(
                SuccessResponse.ok("Tái tạo chỉ mục AI thành công", indexed));
    }
}
