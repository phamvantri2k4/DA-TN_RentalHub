package rentalhub_be.mapper;

import org.springframework.stereotype.Component;
import rentalhub_be.dto.chat.ConversationResponse;
import rentalhub_be.dto.chat.MessageResponse;
import rentalhub_be.entities.ChatMessage;
import rentalhub_be.entities.Conversation;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.User;

/** Chuyển đổi hội thoại/tin nhắn sang DTO theo góc nhìn người gọi. */
@Component
public class ChatMapper {

    /** Hội thoại + góc nhìn: partner là phía đối diện với {@code viewerId}. */
    public ConversationResponse toResponse(Conversation conversation, User viewer) {
        Post post = conversation.getPost();
        User owner = conversation.getOwner();
        if (owner == null && post != null) {
            owner = post.getRoom().getHostel().getOwner();
        }
        User renter = conversation.getRenter();
        User partner = viewer.getId().equals(renter.getId()) ? owner : renter;

        return new ConversationResponse(
                conversation.getId(),
                post != null ? post.getId() : null,
                post != null ? post.getTitle() : null,
                post != null ? post.getRoom().getId() : null,
                post != null ? post.getRoom().getName() : null,
                post != null ? post.getRoom().getHostel().getName() : null,
                owner != null ? owner.getId() : null,
                owner != null ? owner.getFullName() : null,
                owner != null ? owner.getAvatarUrl() : null,
                renter.getId(),
                renter.getFullName(),
                renter.getAvatarUrl(),
                partner != null ? partner.getFullName() : null,
                conversation.getCreatedAt(),
                conversation.getUpdatedAt(),
                null,
                0);
    }

    public MessageResponse toResponse(ChatMessage message) {
        User sender = message.getSender();
        Post post = message.getPost();
        return new MessageResponse(
                message.getId(),
                message.getConversation().getId(),
                sender.getId(),
                sender.getFullName(),
                sender.getAvatarUrl(),
                post != null ? post.getId() : null,
                post != null ? post.getTitle() : null,
                post != null ? post.getRoom().getHostel().getName() : null,
                post != null ? post.getRoom().getName() : null,
                message.getContent(),
                message.getSentAt());
    }
}
