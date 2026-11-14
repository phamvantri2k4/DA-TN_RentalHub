package rentalhub_be.ai.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import rentalhub_be.ai.embedding.EmbeddingMath;
import rentalhub_be.ai.embedding.LocalHashEmbeddingProvider;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.PostSearchDocument;
import rentalhub_be.entities.Room;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.repository.PostSearchDocumentRepository;

class VectorRetrieverTest {

    private PostSearchDocumentRepository documentRepository;
    private PostRepository postRepository;
    private LocalHashEmbeddingProvider embeddingProvider;
    private VectorRetriever retriever;

    @BeforeEach
    void setUp() {
        documentRepository = mock(PostSearchDocumentRepository.class);
        postRepository = mock(PostRepository.class);
        embeddingProvider = new LocalHashEmbeddingProvider("local-hash-v1", 256);
        retriever = new VectorRetriever(documentRepository, postRepository, embeddingProvider);
    }

    private Post publicPost(long id, long roomId) {
        Hostel hostel = new Hostel();
        hostel.setId(30L);
        hostel.setStatus(HostelStatus.ACTIVE);
        Room room = new Room();
        room.setId(roomId);
        room.setHostel(hostel);
        room.setStatus(RoomStatus.AVAILABLE);
        Post post = new Post();
        post.setId(id);
        post.setRoom(room);
        post.setStatus(PostStatus.PUBLISHED);
        return post;
    }

    private PostSearchDocument document(long postId, String content, String model) {
        PostSearchDocument document = new PostSearchDocument();
        document.setId(postId);
        document.setEmbeddingModel(model);
        document.setDimensions(256);
        document.setEmbedding(EmbeddingMath.encode(embeddingProvider.embed(content)));
        return document;
    }

    @Test
    void retrieve_ranksByCosineAndFiltersToPublicPosts() {
        when(documentRepository.findBySyncStatusIn(any())).thenReturn(List.of(
                document(1L, "phòng có máy lạnh ban công thoáng mát", "local-hash-v1"),
                document(2L, "phòng giá rẻ gần chợ", "local-hash-v1")));
        when(postRepository.findAllById(any())).thenReturn(List.of(publicPost(1L, 101L), publicPost(2L, 102L)));

        List<VectorHit> hits = retriever.retrieve(embeddingProvider.embed("phòng có máy lạnh"), 10);

        assertEquals(2, hits.size());
        assertEquals(1L, hits.get(0).postId());
    }

    @Test
    void retrieve_skipsDocumentsWithMismatchedEmbeddingModel() {
        when(documentRepository.findBySyncStatusIn(any())).thenReturn(List.of(
                document(1L, "phòng có máy lạnh", "other-model")));
        when(postRepository.findAllById(any())).thenReturn(List.of(publicPost(1L, 101L)));

        List<VectorHit> hits = retriever.retrieve(embeddingProvider.embed("máy lạnh"), 10);

        assertTrue(hits.isEmpty());
    }

    @Test
    void retrieve_dropsPostsThatAreNoLongerPublic() {
        Post rented = publicPost(2L, 102L);
        rented.setStatus(PostStatus.HIDDEN);
        when(documentRepository.findBySyncStatusIn(any())).thenReturn(List.of(
                document(1L, "phòng thoáng", "local-hash-v1"),
                document(2L, "phòng thoáng", "local-hash-v1")));
        when(postRepository.findAllById(any())).thenReturn(List.of(publicPost(1L, 101L), rented));

        List<VectorHit> hits = retriever.retrieve(embeddingProvider.embed("phòng thoáng"), 10);

        assertEquals(1, hits.size());
        assertEquals(1L, hits.get(0).postId());
    }

    @Test
    void retrieve_emptyStoreReturnsEmpty() {
        when(documentRepository.findBySyncStatusIn(any())).thenReturn(List.of());
        assertTrue(retriever.retrieve(embeddingProvider.embed("gì cũng được"), 5).isEmpty());
    }

    @Test
    void retrieve_respectsTopKLimit() {
        when(documentRepository.findBySyncStatusIn(any())).thenReturn(List.of(
                document(1L, "a", "local-hash-v1"),
                document(2L, "b", "local-hash-v1"),
                document(3L, "c", "local-hash-v1")));
        when(postRepository.findAllById(any())).thenReturn(List.of(
                publicPost(1L, 101L), publicPost(2L, 102L), publicPost(3L, 103L)));

        List<VectorHit> hits = retriever.retrieve(embeddingProvider.embed("phòng"), 2);
        assertEquals(2, hits.size());
    }
}
