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

        Conversation conversation = conversationRepository
                .findByPost_IdAndRenter_Id(post.getId(), principal.userId())
                .orElseGet(() -> {
                    Conversation created = new Conversation();
                    created.setPost(post);
                    created.setRenter(referencedUser(principal.userId()));
                    return conversationRepository.saveAndFlush(created);
                });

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

        Page<Conversation> conversations;
        if ("OWNER".equals(principal.role())) {
            conversations = conversationRepository
                    .findByPost_Room_Hostel_Owner_IdOrderByUpdatedAtDescIdDesc(
                            principal.userId(), pageRequest);
        } else {
            conversations = conversationRepository
                    .findByRenter_IdOrderByUpdatedAtDescIdDesc(principal.userId(), pageRequest);
        }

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

        ChatMessage message = new ChatMessage();
        message.setConversation(conversation);
        message.setSender(referencedUser(principal.userId()));
        message.setContent(request.content().trim());

        ChatMessage saved = chatMessageRepository.saveAndFlush(message);

        // Đưa hội thoại lên đầu danh sách và tự động đánh dấu đã đọc cho người gửi.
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

        Long ownerId = conversation.getPost().getRoom().getHostel().getOwner().getId();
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
        Long ownerId = conversation.getPost().getRoom().getHostel().getOwner().getId();
        return viewerId.equals(ownerId)
                ? conversation.getOwnerLastReadAt()
                : conversation.getRenterLastReadAt();
    }

    private void markReadForSide(Conversation conversation, Long viewerId) {
        LocalDateTime now = LocalDateTime.now();
        Long ownerId = conversation.getPost().getRoom().getHostel().getOwner().getId();
        if (viewerId.equals(ownerId)) {
            conversation.setOwnerLastReadAt(now);
        } else {
            conversation.setRenterLastReadAt(now);
        }
    }
}
