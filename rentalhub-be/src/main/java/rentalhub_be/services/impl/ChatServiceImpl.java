package rentalhub_be.services.impl;

import java.time.LocalDateTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.util.PageRequestUtils;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.chat.ConversationResponse;
import rentalhub_be.dto.chat.CreateConversationRequest;
import rentalhub_be.dto.chat.MessageResponse;
import rentalhub_be.dto.chat.SendMessageRequest;
import rentalhub_be.entities.ChatMessage;
import rentalhub_be.entities.Conversation;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.ChatMapper;
import rentalhub_be.repository.ChatMessageRepository;
import rentalhub_be.repository.ConversationRepository;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.repository.UserRepository;
import rentalhub_be.services.ChatService;

@Service
public class ChatServiceImpl implements ChatService {

    /** Trang mặc định khi client không chỉ định size. */
    private static final int DEFAULT_PAGE_SIZE = 20;

    /** Sắp xếp hội thoại mới hoạt động trước. */
    private static final String CONVERSATION_SORT_FIELD = "updatedAt";

    private final ConversationRepository conversationRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final PostRepository postRepository;
    private final UserRepository userRepository;
    private final ChatMapper chatMapper;

    public ChatServiceImpl(ConversationRepository conversationRepository,
            ChatMessageRepository chatMessageRepository, PostRepository postRepository,
            UserRepository userRepository, ChatMapper chatMapper) {
        this.conversationRepository = conversationRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.postRepository = postRepository;
        this.userRepository = userRepository;
        this.chatMapper = chatMapper;
    }

    @Override
    @Transactional
    public ConversationResponse createOrGetConversation(
            AuthPrincipal principal, CreateConversationRequest request) {
        // Chỉ người thuê mở hội thoại: chủ trọ đã có sẵn hội thoại trong danh sách của mình.
        if (!"RENTER".equals(principal.role())) {
            throw new AppException(ErrorCode.CHAT_FORBIDDEN,
                    "Chỉ người thuê mới có thể bắt đầu hội thoại nhắn tin.", HttpStatus.FORBIDDEN);
        }

        Post post = postRepository.findWithRelationsById(request.postId())
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND,
                        "Không tìm thấy tin đăng.", HttpStatus.NOT_FOUND));

        User owner = post.getRoom().getHostel().getOwner();
        if (owner.getId().equals(principal.userId())) {
            throw new AppException(ErrorCode.CHAT_FORBIDDEN,
                    "Bạn không thể tự nhắn tin cho chính mình.", HttpStatus.FORBIDDEN);
        }

        // Một cặp (chủ trọ, người thuê) chỉ có một hội thoại; unique constraint +
        // INSERT IGNORE xử lý cả trường hợp hai request đồng thời cùng tạo.
        conversationRepository.insertIfAbsent(post.getId(), principal.userId(), owner.getId());
        Conversation conversation = conversationRepository
                .findByOwner_IdAndRenter_Id(owner.getId(), principal.userId())
                .orElseThrow(() -> new AppException(ErrorCode.CHAT_CONVERSATION_NOT_FOUND,
                        "Không thể mở hội thoại.", HttpStatus.INTERNAL_SERVER_ERROR));

        // Mở chat từ tin đăng khác chỉ đổi ngữ cảnh đang tham chiếu, không tạo
        // hội thoại mới và không đẩy hội thoại lên đầu danh sách.
        if (conversation.getPost() == null
                || !post.getId().equals(conversation.getPost().getId())) {
            conversationRepository.updatePostContext(conversation.getId(), post.getId());
            conversation.setPost(post);
        }

        ConversationResponse response = chatMapper.toResponse(conversation,
                referencedUser(principal.userId()));
        return withLastMessageAndUnread(response, conversation, principal.userId());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ConversationResponse> getConversations(
            AuthPrincipal principal, Pageable pageable) {
        Pageable pageRequest = PageRequestUtils.sanitize(
                pageable, DEFAULT_PAGE_SIZE, PageRequestUtils.desc(CONVERSATION_SORT_FIELD));

        // Cùng một truy vấn cho cả hai phía: người dùng tham gia với vai trò
        // owner hoặc renter của hội thoại.
        Page<Conversation> conversations = conversationRepository
                .findByOwner_IdOrRenter_IdOrderByUpdatedAtDescIdDesc(
                        principal.userId(), principal.userId(), pageRequest);

        return PageResponse.of(conversations.map(conversation -> {
            ConversationResponse response = chatMapper.toResponse(conversation, referencedUser(principal.userId()));
            return withLastMessageAndUnread(response, conversation, principal.userId());
        }));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<MessageResponse> getMessages(
            AuthPrincipal principal, Long conversationId, Pageable pageable) {
        Conversation conversation = requireParticipant(conversationId, principal.userId());
        Pageable pageRequest = PageRequestUtils.sanitize(
                pageable, DEFAULT_PAGE_SIZE, PageRequestUtils.desc("sentAt"));
        Page<ChatMessage> messages =
                chatMessageRepository.findByConversation_IdOrderBySentAtDescIdDesc(
                        conversation.getId(), pageRequest);
        return PageResponse.of(messages.map(chatMapper::toResponse));
    }

    @Override
    @Transactional
    public MessageResponse sendMessage(
            AuthPrincipal principal, Long conversationId, SendMessageRequest request) {
        Conversation conversation = requireParticipant(conversationId, principal.userId());
        Post contextPost = resolveContextPost(conversation, request.postId());

        ChatMessage message = new ChatMessage();
        message.setConversation(conversation);
        message.setPost(contextPost);
        message.setSender(referencedUser(principal.userId()));
        message.setContent(request.content().trim());

        ChatMessage saved = chatMessageRepository.saveAndFlush(message);

        // Tin nhắn mới quyết định thời gian hoạt động cuối; đồng thời ghi nhớ
        // ngữ cảnh tin đăng đang trao đổi và tự đánh dấu đã đọc cho người gửi.
        if (contextPost != null) {
            conversation.setPost(contextPost);
        }
        conversation.setUpdatedAt(LocalDateTime.now());
        markReadForSide(conversation, principal.userId());
        conversationRepository.save(conversation);

        return chatMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public ConversationResponse markConversationRead(
            AuthPrincipal principal, Long conversationId) {
        Conversation conversation = requireParticipant(conversationId, principal.userId());
        markReadForSide(conversation, principal.userId());
        conversationRepository.save(conversation);

        return withLastMessageAndUnread(
                chatMapper.toResponse(conversation, referencedUser(principal.userId())),
                conversation,
                principal.userId());
    }

    @Override
    @Transactional(readOnly = true)
    public long getUnreadCount(AuthPrincipal principal) {
        return chatMessageRepository.countUnreadForUser(principal.userId());
    }

    /** Hội thoại mà người gọi phải là renter hoặc owner của tin đăng — 404/403. */
    private Conversation requireParticipant(Long conversationId, Long userId) {
        Conversation conversation = conversationRepository.findWithRelationsById(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.CHAT_CONVERSATION_NOT_FOUND,
                        "Không tìm thấy hội thoại.", HttpStatus.NOT_FOUND));

        Long ownerId = ownerOf(conversation).getId();
        Long renterId = conversation.getRenter().getId();
        if (!userId.equals(renterId) && !userId.equals(ownerId)) {
            throw new AppException(ErrorCode.CHAT_FORBIDDEN,
                    "Bạn không tham gia hội thoại này.", HttpStatus.FORBIDDEN);
        }
        return conversation;
    }

    /** Người trong hội thoại: người gọi luôn là người thật từ DB, không tin client. */
    private User referencedUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND,
                        "Không tìm thấy người dùng.", HttpStatus.NOT_FOUND));
    }

    /** Điền tin nhắn cuối + số tin chưa đọc của phía {@code viewerId}. */
    private ConversationResponse withLastMessageAndUnread(
            ConversationResponse response, Conversation conversation, Long viewerId) {
        ChatMessage lastMessage = chatMessageRepository
                .findFirstByConversation_IdOrderBySentAtDescIdDesc(conversation.getId())
                .orElse(null);

        ConversationResponse.LastMessagePreview preview = null;
        long unreadCount = 0;
        if (lastMessage != null) {
            preview = new ConversationResponse.LastMessagePreview(
                    lastMessage.getId(),
                    lastMessage.getSender().getId(),
                    lastMessage.getSender().getFullName(),
                    lastMessage.getContent(),
                    lastMessage.getSentAt());

            LocalDateTime viewerLastRead = viewerLastReadAt(conversation, viewerId);
            boolean lastIsFromPartner = !lastMessage.getSender().getId().equals(viewerId);
            if (lastIsFromPartner) {
                // Chưa từng đọc (LastReadAt null) → đếm mọi tin của đối tác;
                // đã đọc rồi → chỉ đếm tin sau mốc đã đọc.
                unreadCount = viewerLastRead == null
                        ? chatMessageRepository.countByConversation_IdAndSender_IdNot(
                                conversation.getId(), viewerId)
                        : (lastMessage.getSentAt().isAfter(viewerLastRead)
                                ? chatMessageRepository.countByConversation_IdAndSender_IdNotAndSentAtAfter(
                                        conversation.getId(), viewerId, viewerLastRead)
                                : 0);
            }
        }

        return new ConversationResponse(
                response.id(),
                response.postId(),
                response.postTitle(),
                response.roomId(),
                response.roomName(),
                response.hostelName(),
                response.ownerId(),
                response.ownerName(),
                response.ownerAvatarUrl(),
                response.renterId(),
                response.renterName(),
                response.renterAvatarUrl(),
                response.partnerName(),
                response.createdAt(),
                response.updatedAt(),
                preview,
                unreadCount);
    }

    private LocalDateTime viewerLastReadAt(Conversation conversation, Long viewerId) {
        Long ownerId = ownerOf(conversation).getId();
        return viewerId.equals(ownerId)
                ? conversation.getOwnerLastReadAt()
                : conversation.getRenterLastReadAt();
    }

    private void markReadForSide(Conversation conversation, Long viewerId) {
        LocalDateTime now = LocalDateTime.now();
        Long ownerId = ownerOf(conversation).getId();
        if (viewerId.equals(ownerId)) {
            conversation.setOwnerLastReadAt(now);
        } else {
            conversation.setRenterLastReadAt(now);
        }
    }

    /** Ngữ cảnh tin đăng của tin nhắn: ưu tiên postId client gửi, không thì post hiện tại. */
    private Post resolveContextPost(Conversation conversation, Long postId) {
        if (postId == null) {
            return conversation.getPost();
        }
        Post post = postRepository.findWithRelationsById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND,
                        "Không tìm thấy tin đăng.", HttpStatus.NOT_FOUND));
        Long postOwnerId = post.getRoom().getHostel().getOwner().getId();
        if (!ownerOf(conversation).getId().equals(postOwnerId)) {
            throw new AppException(ErrorCode.CHAT_FORBIDDEN,
                    "Tin đăng không thuộc chủ trọ của hội thoại này.", HttpStatus.FORBIDDEN);
        }
        return post;
    }

    /** Chủ trọ của hội thoại — fallback cho dữ liệu cũ trước khi có cột OwnerId. */
    private User ownerOf(Conversation conversation) {
        if (conversation.getOwner() != null) {
            return conversation.getOwner();
        }
        return conversation.getPost().getRoom().getHostel().getOwner();
    }
}
