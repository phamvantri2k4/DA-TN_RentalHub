package rentalhub_be.services;

import rentalhub_be.dto.reviews.RoomReviewSummaryResponse;

public interface RoomReviewSummaryService {

    RoomReviewSummaryResponse getSummary(Long roomId);

    RoomReviewSummaryResponse refreshSummary(Long roomId);

    /** Called in the review transaction; marks a cached narrative stale without calling an AI. */
    void markDirty(Long roomId);
}
