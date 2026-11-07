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
        User owner = post.getRoom().getHostel().getOwner();
        User renter = conversation.getRenter();
        User partner = viewer.getId().equals(renter.getId()) ? owner : renter;

        return new ConversationResponse(
                conversation.getId(),
                post.getId(),
                post.getTitle(),
                post.getRoom().getId(),
                post.getRoom().getName(),
                post.getRoom().getHostel().getName(),
                owner.getId(),
                owner.getFullName(),
                renter.getId(),
                renter.getFullName(),
                renter.getAvatarUrl(),
                partner.getFullName(),
                conversation.getCreatedAt(),
                conversation.getUpdatedAt(),
                null,
                0);
    }

    public MessageResponse toResponse(ChatMessage message) {
        User sender = message.getSender();
        return new MessageResponse(
                message.getId(),
                message.getConversation().getId(),
                sender.getId(),
                sender.getFullName(),
                sender.getAvatarUrl(),
                message.getContent(),
                message.getSentAt());
    }
}
