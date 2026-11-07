package rentalhub_be.mapper;

import org.springframework.stereotype.Component;
import rentalhub_be.dto.reviews.ReviewResponse;
import rentalhub_be.entities.Review;
import rentalhub_be.entities.User;

@Component
public class ReviewMapper {

    public ReviewResponse toResponse(Review review) {
        User tenant = review.getTenant();
        return new ReviewResponse(
                review.getId(),
                review.getRentalContract().getId(),
                tenant.getId(),
                tenant.getFullName(),
                tenant.getAvatarUrl(),
                review.getOwner().getId(),
                review.getRoomId(),
                review.getRoomName(),
                review.getRating(),
                review.getOwnerRating(),
                review.getComment(),
                review.getStatus(),
                review.getCreatedAt(),
                review.getUpdatedAt());
    }
}
