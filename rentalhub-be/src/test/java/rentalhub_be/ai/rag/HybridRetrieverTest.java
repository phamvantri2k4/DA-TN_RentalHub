package rentalhub_be.ai.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import rentalhub_be.ai.model.SearchCriteria;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.Room;

class HybridRetrieverTest {

    private Post post(long id, long price) {
        Hostel hostel = new Hostel();
        hostel.setId(30L);
        hostel.setStatus(HostelStatus.ACTIVE);
        hostel.setAddress("12 Lê Lợi");
        Room room = new Room();
        room.setId(id + 100);
        room.setHostel(hostel);
        room.setStatus(RoomStatus.AVAILABLE);
        room.setPrice(BigDecimal.valueOf(price));
        room.setArea(BigDecimal.valueOf(25));
        Post post = new Post();
        post.setId(id);
        post.setRoom(room);
        post.setStatus(PostStatus.PUBLISHED);
        post.setTitle("Phòng " + id);
        post.setDescription("Mô tả");
        post.setCreatedAt(LocalDateTime.now());
        return post;
    }

    private HybridRetriever.HybridQuery query() {
        SearchCriteria criteria = new SearchCriteria();
        return new HybridRetriever.HybridQuery(new double[] {1.0}, criteria, false, null, null,
                Map.of(), Map.of(), false);
    }

    @Test
    void retrieve_fusesBothChannels() {
        VectorRetriever vectorRetriever = mock(VectorRetriever.class);
        when(vectorRetriever.retrieve(anyDoubleArray(), anyInt(), anySet()))
                .thenReturn(List.of(new VectorHit(2L, 0.9), new VectorHit(1L, 0.3)));
        HybridRetriever retriever = new HybridRetriever(vectorRetriever);

        HybridRetriever.HybridResult result = retriever.retrieve(
                List.of(post(1L, 1_500_000), post(2L, 2_000_000), post(3L, 1_000_000)), query());

        assertEquals(3, result.structuredOrder().size());
        assertEquals(List.of(2L, 1L), result.vectorOrder());
        assertTrue(result.vectorChannelUsed());
        assertTrue(result.fusion(2L) > 0.0);
    }

    @Test
    void retrieve_vectorChannelCannotSurfaceNonEligibleRoom() {
        VectorRetriever vectorRetriever = mock(VectorRetriever.class);
        // Vector store trả về bài đăng 99 — không nằm trong tập ứng viên đã qua điều kiện bắt buộc.
        when(vectorRetriever.retrieve(anyDoubleArray(), anyInt(), anySet()))
                .thenReturn(List.of(new VectorHit(99L, 0.99)));
        HybridRetriever retriever = new HybridRetriever(vectorRetriever);

        HybridRetriever.HybridResult result = retriever.retrieve(
                List.of(post(1L, 1_500_000), post(2L, 2_000_000)), query());

        assertTrue(result.vectorOrder().isEmpty());
        assertFalse(result.vectorChannelUsed());
        assertEquals(0.0, result.fusion(99L), 1e-9);
    }

    @Test
    void retrieve_emptyCandidatesReturnsEmpty() {
        HybridRetriever retriever = new HybridRetriever(mock(VectorRetriever.class));
        HybridRetriever.HybridResult result = retriever.retrieve(List.of(), query());
        assertTrue(result.structuredOrder().isEmpty());
        assertFalse(result.vectorChannelUsed());
    }

    private double[] anyDoubleArray() {
        return org.mockito.ArgumentMatchers.any(double[].class);
    }
}
