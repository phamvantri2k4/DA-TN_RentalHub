package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.chat.ConversationResponse;
import rentalhub_be.dto.chat.CreateConversationRequest;
import rentalhub_be.dto.chat.MessageResponse;
import rentalhub_be.dto.chat.SendMessageRequest;
import rentalhub_be.entities.ChatMessage;
import rentalhub_be.entities.Conversation;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.Room;
import rentalhub_be.entities.User;
import rentalhub_be.mapper.ChatMapper;
import rentalhub_be.repository.ChatMessageRepository;
import rentalhub_be.repository.ConversationRepository;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.repository.UserRepository;

class ChatServiceImplTest {

    private static final Long RENTER_ID = 3L;
    private static final Long OTHER_USER_ID = 4L;
    private static final Long OWNER_ID = 7L;
    private static final Long ROOM_ID = 9L;
    private static final Long POST_ID = 11L;
    private static final Long CONVERSATION_ID = 33L;

    private ConversationRepository conversationRepository;
    private ChatMessageRepository chatMessageRepository;
    private PostRepository postRepository;
    private UserRepository userRepository;
    private ChatMapper chatMapper;
    private ChatServiceImpl chatService;

    private User owner;
    private User renter;
    private Hostel hostel;
    private Room room;
    private Post post;
    private Conversation conversation;
    private AuthPrincipal renterPrincipal;
    private AuthPrincipal ownerPrincipal;

    @BeforeEach
    void setUp() {
        conversationRepository = mock(ConversationRepository.class);
        chatMessageRepository = mock(ChatMessageRepository.class);
        postRepository = mock(PostRepository.class);
        userRepository = mock(UserRepository.class);
        chatMapper = new ChatMapper();
        chatService = new ChatServiceImpl(
                conversationRepository, chatMessageRepository, postRepository,
                userRepository, chatMapper);

        owner = mock(User.class);
        when(owner.getId()).thenReturn(OWNER_ID);
        when(owner.getFullName()).thenReturn("Chủ trọ Test");

        renter = mock(User.class);
        when(renter.getId()).thenReturn(RENTER_ID);
        when(renter.getFullName()).thenReturn("Người thuê Test");
        when(renter.getAvatarUrl()).thenReturn(null);

        hostel = mock(Hostel.class);
        when(hostel.getName()).thenReturn("Nhà trọ Test");
        when(hostel.getOwner()).thenReturn(owner);

        room = mock(Room.class);
        when(room.getId()).thenReturn(ROOM_ID);
        when(room.getName()).thenReturn("Phòng 101");
        when(room.getHostel()).thenReturn(hostel);

        post = mock(Post.class);
        when(post.getId()).thenReturn(POST_ID);
        when(post.getTitle()).thenReturn("Phòng cho thuê giá tốt");
        when(post.getRoom()).thenReturn(room);

        conversation = mock(Conversation.class);
        when(conversation.getId()).thenReturn(CONVERSATION_ID);
        when(conversation.getPost()).thenReturn(post);
        when(conversation.getRenter()).thenReturn(renter);
        when(conversation.getCreatedAt()).thenReturn(LocalDateTime.now().minusDays(1));
        when(conversation.getUpdatedAt()).thenReturn(LocalDateTime.now());

        renterPrincipal = new AuthPrincipal(100L, RENTER_ID, "renter", "r@t.vn", "Người thuê Test", "RENTER");
        ownerPrincipal = new AuthPrincipal(101L, OWNER_ID, "owner", "o@t.vn", "Chủ trọ Test", "OWNER");
    }

    @Test
    void createOrGetConversation_createsConversationForOwnerRenterPair() {
        when(postRepository.findWithRelationsById(POST_ID)).thenReturn(Optional.of(post));
        when(userRepository.findById(RENTER_ID)).thenReturn(Optional.of(renter));
        when(conversationRepository.findByOwner_IdAndRenter_Id(OWNER_ID, RENTER_ID))
                .thenReturn(Optional.of(conversation));
        when(chatMessageRepository.findFirstByConversation_IdOrderBySentAtDescIdDesc(CONVERSATION_ID))
                .thenReturn(Optional.empty());

        ConversationResponse response = chatService.createOrGetConversation(
                renterPrincipal, new CreateConversationRequest(POST_ID));

        assertEquals(CONVERSATION_ID, response.id());
        assertEquals(POST_ID, response.postId());
        assertEquals(0, response.unreadCount());
        assertNotNull(response.partnerName());
        assertEquals("Chủ trọ Test", response.partnerName());
        verify(conversationRepository).insertIfAbsent(POST_ID, RENTER_ID, OWNER_ID);
        verify(conversationRepository, never()).updatePostContext(any(), any());
    }

    @Test
    void createOrGetConversation_reusesExistingPairConversationForAnotherPost() {
        Post otherPost = mock(Post.class);
        when(otherPost.getId()).thenReturn(44L);
        when(otherPost.getTitle()).thenReturn("Phòng khác cùng chủ trọ");
        when(otherPost.getRoom()).thenReturn(room);

        when(postRepository.findWithRelationsById(44L)).thenReturn(Optional.of(otherPost));
        when(userRepository.findById(RENTER_ID)).thenReturn(Optional.of(renter));
        when(conversationRepository.findByOwner_IdAndRenter_Id(OWNER_ID, RENTER_ID))
                .thenReturn(Optional.of(conversation));
        when(chatMessageRepository.findFirstByConversation_IdOrderBySentAtDescIdDesc(CONVERSATION_ID))
                .thenReturn(Optional.empty());

        ConversationResponse response = chatService.createOrGetConversation(
                renterPrincipal, new CreateConversationRequest(44L));

        assertEquals(CONVERSATION_ID, response.id());
        verify(conversationRepository).insertIfAbsent(44L, RENTER_ID, OWNER_ID);
        verify(conversationRepository).updatePostContext(CONVERSATION_ID, 44L);
        verify(conversation).setPost(otherPost);
    }

    @Test
    void createOrGetConversation_forbiddenForOwner() {
        AppException exception = assertThrows(AppException.class,
                () -> chatService.createOrGetConversation(
                        ownerPrincipal, new CreateConversationRequest(POST_ID)));

        assertEquals(ErrorCode.CHAT_FORBIDDEN, exception.getErrorCode());
        verify(postRepository, never()).findWithRelationsById(any());
    }

    @Test
    void createOrGetConversation_postNotFound() {
        when(postRepository.findWithRelationsById(POST_ID)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> chatService.createOrGetConversation(
                        renterPrincipal, new CreateConversationRequest(POST_ID)));

        assertEquals(ErrorCode.POST_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void getConversations_forRenter_mapsUnreadCount() {
        when(userRepository.findById(RENTER_ID)).thenReturn(Optional.of(renter));
        when(conversationRepository.findByOwner_IdOrRenter_IdOrderByUpdatedAtDescIdDesc(
                eq(RENTER_ID), eq(RENTER_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(java.util.List.of(conversation)));
        when(conversation.getRenterLastReadAt()).thenReturn(LocalDateTime.now().minusHours(2));
        when(chatMessageRepository.findFirstByConversation_IdOrderBySentAtDescIdDesc(CONVERSATION_ID))
                .thenReturn(Optional.of(messageFrom(owner, LocalDateTime.now().minusMinutes(30))));
        when(chatMessageRepository.countByConversation_IdAndSender_IdNotAndSentAtAfter(
                eq(CONVERSATION_ID), eq(RENTER_ID), any(LocalDateTime.class)))
                .thenReturn(2L);

        var result = chatService.getConversations(renterPrincipal, PageRequest.of(0, 20));

        assertEquals(1, result.content().size());
        assertEquals(2, result.content().get(0).unreadCount());
        assertEquals("Chủ trọ Test", result.content().get(0).partnerName());
        assertNotNull(result.content().get(0).lastMessage());
    }

    @Test
    void getConversations_forOwner_usesOwnerQueryAndReadMarker() {
        when(userRepository.findById(OWNER_ID)).thenReturn(Optional.of(owner));
        when(conversationRepository.findByOwner_IdOrRenter_IdOrderByUpdatedAtDescIdDesc(
                eq(OWNER_ID), eq(OWNER_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(java.util.List.of(conversation)));
        when(conversation.getOwnerLastReadAt()).thenReturn(LocalDateTime.now());
        when(chatMessageRepository.findFirstByConversation_IdOrderBySentAtDescIdDesc(CONVERSATION_ID))
                .thenReturn(Optional.of(messageFrom(renter, LocalDateTime.now().minusMinutes(30))));

        var result = chatService.getConversations(ownerPrincipal, PageRequest.of(0, 20));

        assertEquals(1, result.content().size());
        // Owner đã đọc sau khi tin nhắn gửi → không có tin chưa đọc.
        assertEquals(0, result.content().get(0).unreadCount());
        assertEquals("Người thuê Test", result.content().get(0).partnerName());
    }

    @Test
    void sendMessage_savesMessageAndMarksReadForSender() {
        when(conversationRepository.findWithRelationsById(CONVERSATION_ID))
                .thenReturn(Optional.of(conversation));
        when(userRepository.findById(RENTER_ID)).thenReturn(Optional.of(renter));
        when(conversation.getPost()).thenReturn(post);
        when(post.getRoom()).thenReturn(room);
        when(room.getHostel()).thenReturn(hostel);
        when(hostel.getOwner()).thenReturn(owner);
        when(chatMessageRepository.saveAndFlush(any(ChatMessage.class)))
                .thenAnswer(invocation -> {
                    ChatMessage saved = invocation.getArgument(0);
                    return saved;
                });

        MessageResponse response = chatService.sendMessage(
                renterPrincipal, CONVERSATION_ID, new SendMessageRequest("  Xin chào  "));

        assertEquals("Xin chào", response.content());
        assertEquals(RENTER_ID, response.senderId());

        // Người gửi tự động đánh dấu đã đọc phía của mình.
        verify(conversation).setRenterLastReadAt(any(LocalDateTime.class));
        verify(conversation).setUpdatedAt(any(LocalDateTime.class));
        verify(conversationRepository).save(conversation);
    }

    @Test
    void sendMessage_forbiddenForOutsider() {
        when(conversationRepository.findWithRelationsById(CONVERSATION_ID))
                .thenReturn(Optional.of(conversation));
        when(room.getHostel()).thenReturn(hostel);
        when(hostel.getOwner()).thenReturn(owner);

        AuthPrincipal outsider = new AuthPrincipal(
                102L, OTHER_USER_ID, "other", "x@t.vn", "Người lạ", "RENTER");

        AppException exception = assertThrows(AppException.class,
                () -> chatService.sendMessage(
                        outsider, CONVERSATION_ID, new SendMessageRequest("Spam")));

        assertEquals(ErrorCode.CHAT_FORBIDDEN, exception.getErrorCode());
        verify(chatMessageRepository, never()).saveAndFlush(any(ChatMessage.class));
    }

    @Test
    void getMessages_conversationNotFound() {
        when(conversationRepository.findWithRelationsById(CONVERSATION_ID))
                .thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> chatService.getMessages(renterPrincipal, CONVERSATION_ID, PageRequest.of(0, 20)));

        assertEquals(ErrorCode.CHAT_CONVERSATION_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void markConversationRead_updatesRenterSideMarker() {
        when(conversationRepository.findWithRelationsById(CONVERSATION_ID))
                .thenReturn(Optional.of(conversation));
        when(userRepository.findById(RENTER_ID)).thenReturn(Optional.of(renter));
        when(room.getHostel()).thenReturn(hostel);
        when(hostel.getOwner()).thenReturn(owner);
        when(chatMessageRepository.findFirstByConversation_IdOrderBySentAtDescIdDesc(CONVERSATION_ID))
                .thenReturn(Optional.empty());

        ConversationResponse response = chatService.markConversationRead(renterPrincipal, CONVERSATION_ID);

        // Người thuê đánh dấu đã đọc phía của mình.
        verify(conversation).setRenterLastReadAt(any(LocalDateTime.class));
        verify(conversationRepository).save(conversation);
        assertEquals(CONVERSATION_ID, response.id());
    }

    @Test
    void getUnreadCount_returnsTotalAcrossConversations() {
        when(chatMessageRepository.countUnreadForUser(RENTER_ID)).thenReturn(5L);

        assertEquals(5L, chatService.getUnreadCount(renterPrincipal));
        verify(chatMessageRepository).countUnreadForUser(RENTER_ID);
    }

    @Test
    void sendMessage_keepsThePostContextOfTheMessage() {
        Post otherPost = mock(Post.class);
        when(otherPost.getId()).thenReturn(44L);
        when(otherPost.getTitle()).thenReturn("Phòng khác cùng chủ trọ");
        when(otherPost.getRoom()).thenReturn(room);

        when(conversationRepository.findWithRelationsById(CONVERSATION_ID))
                .thenReturn(Optional.of(conversation));
        when(postRepository.findWithRelationsById(44L)).thenReturn(Optional.of(otherPost));
        when(userRepository.findById(RENTER_ID)).thenReturn(Optional.of(renter));
        when(chatMessageRepository.saveAndFlush(any(ChatMessage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MessageResponse response = chatService.sendMessage(
                renterPrincipal, CONVERSATION_ID,
                new SendMessageRequest("Phòng này còn không?", 44L));

        assertEquals(44L, response.postId());
        assertEquals("Phòng khác cùng chủ trọ", response.postTitle());
        assertEquals("Nhà trọ Test", response.postHostelName());
        assertEquals("Phòng 101", response.postRoomName());
        verify(conversation).setPost(otherPost);
    }

    @Test
    void sendMessage_rejectsPostContextFromAnotherOwner() {
        User anotherOwner = mock(User.class);
        when(anotherOwner.getId()).thenReturn(99L);
        Hostel anotherHostel = mock(Hostel.class);
        when(anotherHostel.getOwner()).thenReturn(anotherOwner);
        Room anotherRoom = mock(Room.class);
        when(anotherRoom.getHostel()).thenReturn(anotherHostel);
        Post anotherPost = mock(Post.class);
        when(anotherPost.getId()).thenReturn(88L);
        when(anotherPost.getRoom()).thenReturn(anotherRoom);

        when(conversationRepository.findWithRelationsById(CONVERSATION_ID))
                .thenReturn(Optional.of(conversation));
        when(postRepository.findWithRelationsById(88L)).thenReturn(Optional.of(anotherPost));

        AppException exception = assertThrows(AppException.class,
                () -> chatService.sendMessage(
                        renterPrincipal, CONVERSATION_ID,
                        new SendMessageRequest("Hỏi nhầm chủ trọ", 88L)));

        assertEquals(ErrorCode.CHAT_FORBIDDEN, exception.getErrorCode());
        verify(chatMessageRepository, never()).saveAndFlush(any(ChatMessage.class));
    }

    private ChatMessage messageFrom(User sender, LocalDateTime sentAt) {
        ChatMessage message = new ChatMessage();
        message.setConversation(conversation);
        message.setSender(sender);
        message.setContent("Tin nhắn thử");
        message.setSentAt(sentAt);
        return message;
    }
}
