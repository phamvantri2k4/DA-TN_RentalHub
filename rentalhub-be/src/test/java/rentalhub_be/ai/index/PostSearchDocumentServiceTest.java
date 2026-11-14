package rentalhub_be.ai.index;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import rentalhub_be.ai.embedding.EmbeddingProvider;
import rentalhub_be.ai.embedding.FallbackEmbeddingProvider;
import rentalhub_be.ai.embedding.LocalHashEmbeddingProvider;
import rentalhub_be.common.constant.HostelStatus;
import rentalhub_be.common.constant.PostStatus;
import rentalhub_be.common.constant.RoomStatus;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.PostSearchDocument;
import rentalhub_be.entities.Room;
import rentalhub_be.repository.AmenityRepository;
import rentalhub_be.repository.PostRepository;
import rentalhub_be.repository.PostSearchDocumentRepository;
import rentalhub_be.repository.RoomAmenityRepository;
import tools.jackson.databind.json.JsonMapper;

class PostSearchDocumentServiceTest {

    private PostRepository postRepository;
    private PostSearchDocumentRepository documentRepository;
    private AmenityRepository amenityRepository;
    private RoomAmenityRepository roomAmenityRepository;
    private PostSearchDocumentService service;

    @BeforeEach
    void setUp() {
        postRepository = mock(PostRepository.class);
        documentRepository = mock(PostSearchDocumentRepository.class);
        amenityRepository = mock(AmenityRepository.class);
        roomAmenityRepository = mock(RoomAmenityRepository.class);
        EmbeddingProvider embeddingProvider = new LocalHashEmbeddingProvider("local-hash-v1", 256);

        when(roomAmenityRepository.findByRoomId(any())).thenReturn(List.of());
        service = new PostSearchDocumentService(
                postRepository, documentRepository, amenityRepository, roomAmenityRepository,
                embeddingProvider, JsonMapper.builder().build());
    }

    private Post post(String status, String roomStatus, String hostelStatus) {
        Hostel hostel = new Hostel();
        hostel.setId(30L);
        hostel.setName("Nhà trọ An");
        hostel.setAddress("12 Lê Lợi");
        hostel.setProvince("Tỉnh Gia Lai");
        hostel.setStatus(hostelStatus);

        Room room = new Room();
        room.setId(20L);
        room.setHostel(hostel);
        room.setName("Phòng 101");
        room.setPrice(BigDecimal.valueOf(1_500_000));
        room.setArea(BigDecimal.valueOf(25));
        room.setStatus(roomStatus);

        Post post = new Post();
        post.setId(10L);
        post.setRoom(room);
        post.setTitle("Cho thuê phòng 101");
        post.setDescription("Phòng đẹp");
        post.setStatus(status);
        return post;
    }

    @Test
    void indexPost_writesDocumentAndEmbeddingForPublicPost() {
        when(postRepository.findWithRelationsById(10L)).thenReturn(Optional.of(post(
                PostStatus.PUBLISHED, RoomStatus.AVAILABLE, HostelStatus.ACTIVE)));
        when(documentRepository.findById(10L)).thenReturn(Optional.empty());
        when(documentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.indexPost(10L);

        ArgumentCaptor<PostSearchDocument> captor = ArgumentCaptor.forClass(PostSearchDocument.class);
        verify(documentRepository).save(captor.capture());
        PostSearchDocument saved = captor.getValue();
        assertEquals(PostSearchDocumentService.STATUS_SYNCED, saved.getSyncStatus());
        assertEquals(10L, saved.getId());
        assertEquals(20L, saved.getRoomId());
        assertNotNull(saved.getEmbedding());
        assertTrue(saved.getEmbedding().startsWith("["));
        assertEquals(256, saved.getDimensions());
        assertEquals("local-hash-v1", saved.getEmbeddingModel());
    }

    @Test
    void indexPost_isIdempotentWhenContentUnchanged() {
        when(postRepository.findWithRelationsById(10L)).thenReturn(Optional.of(post(
                PostStatus.PUBLISHED, RoomStatus.AVAILABLE, HostelStatus.ACTIVE)));
        when(documentRepository.findById(10L)).thenReturn(Optional.empty());
        ArgumentCaptor<PostSearchDocument> captor = ArgumentCaptor.forClass(PostSearchDocument.class);
        when(documentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.indexPost(10L);
        verify(documentRepository, times(1)).save(captor.capture());

        // Lần index sau trả về đúng tài liệu vừa lưu → phải bỏ qua, không ghi lại.
        PostSearchDocument existing = captor.getValue();
        when(documentRepository.findById(10L)).thenReturn(Optional.of(existing));

        service.indexPost(10L);
        verify(documentRepository, times(1)).save(any());
    }

    @Test
    void indexPost_marksInactiveWhenNotPubliclyVisible() {
        when(postRepository.findWithRelationsById(10L)).thenReturn(Optional.of(post(
                PostStatus.HIDDEN, RoomStatus.AVAILABLE, HostelStatus.ACTIVE)));

        PostSearchDocument existing = new PostSearchDocument();
        existing.setId(10L);
        existing.setRoomId(20L);
        existing.setSyncStatus(PostSearchDocumentService.STATUS_SYNCED);
        when(documentRepository.findById(10L)).thenReturn(Optional.of(existing));
        when(documentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.indexPost(10L);

        ArgumentCaptor<PostSearchDocument> captor = ArgumentCaptor.forClass(PostSearchDocument.class);
        verify(documentRepository).save(captor.capture());
        assertEquals(PostSearchDocumentService.STATUS_INACTIVE, captor.getValue().getSyncStatus());
    }

    @Test
    void indexPost_deletesDocumentWhenPostMissing() {
        when(postRepository.findWithRelationsById(10L)).thenReturn(Optional.empty());

        service.indexPost(10L);

        verify(documentRepository).deleteById(10L);
        verify(documentRepository, never()).save(any());
    }

    @Test
    void indexPost_storesFallbackVectorWithTheActualFallbackModel() {
        EmbeddingProvider primary = mock(EmbeddingProvider.class);
        when(primary.model()).thenReturn("openai-compatible-v2:multilingual-model:256");
        when(primary.dimensions()).thenReturn(256);
        when(primary.embed(any())).thenThrow(new IllegalStateException("provider unavailable"));
        EmbeddingProvider fallback = new LocalHashEmbeddingProvider("local-hash-fallback-v1", 256);
        service = new PostSearchDocumentService(
                postRepository, documentRepository, amenityRepository, roomAmenityRepository,
                new FallbackEmbeddingProvider(primary, fallback), JsonMapper.builder().build());
        when(postRepository.findWithRelationsById(10L)).thenReturn(Optional.of(post(
                PostStatus.PUBLISHED, RoomStatus.AVAILABLE, HostelStatus.ACTIVE)));
        when(documentRepository.findById(10L)).thenReturn(Optional.empty());
        when(documentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.indexPost(10L);

        ArgumentCaptor<PostSearchDocument> captor = ArgumentCaptor.forClass(PostSearchDocument.class);
        verify(documentRepository).save(captor.capture());
        assertEquals("local-hash-fallback-v1", captor.getValue().getEmbeddingModel());
        assertEquals(256, captor.getValue().getDimensions());
    }

    @Test
    void syncPending_reindexesOutdatedVectorsAndDeletesOrphanedDocuments() {
        Post existingPost = post(PostStatus.PUBLISHED, RoomStatus.AVAILABLE, HostelStatus.ACTIVE);
        PostSearchDocument outdated = new PostSearchDocument();
        outdated.setId(10L);
        outdated.setRoomId(20L);
        outdated.setContentHash("old-hash");
        outdated.setDocument("old content");
        outdated.setEmbeddingModel("old-model");
        outdated.setDimensions(128);
        outdated.setSyncStatus(PostSearchDocumentService.STATUS_SYNCED);
        when(documentRepository.findBySyncStatusIn(List.of(
                PostSearchDocumentService.STATUS_PENDING, PostSearchDocumentService.STATUS_FAILED)))
                .thenReturn(List.of());
        when(documentRepository.findOutdatedBySyncStatusIn(List.of(PostSearchDocumentService.STATUS_SYNCED),
                "local-hash-v1", 256)).thenReturn(List.of(outdated));
        when(documentRepository.findOrphanedPostIds()).thenReturn(List.of(99L));
        when(postRepository.findWithRelationsById(10L)).thenReturn(Optional.of(existingPost));
        when(documentRepository.findById(10L)).thenReturn(Optional.of(outdated));
        when(documentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        int retried = service.syncPending();

        assertEquals(1, retried);
        assertEquals("local-hash-v1", outdated.getEmbeddingModel());
        assertEquals(256, outdated.getDimensions());
        verify(documentRepository).deleteById(99L);
        verify(documentRepository).save(outdated);
    }

    @Test
    void syncPending_recoversPostWhenIndexEventWasMissed() {
        Post missingPost = post(PostStatus.PUBLISHED, RoomStatus.AVAILABLE, HostelStatus.ACTIVE);
        missingPost.setId(11L);
        when(documentRepository.findBySyncStatusIn(List.of(
                PostSearchDocumentService.STATUS_PENDING, PostSearchDocumentService.STATUS_FAILED)))
                .thenReturn(List.of());
        when(documentRepository.findOutdatedBySyncStatusIn(List.of(PostSearchDocumentService.STATUS_SYNCED),
                "local-hash-v1", 256)).thenReturn(List.of());
        when(documentRepository.findOrphanedPostIds()).thenReturn(List.of());
        when(postRepository.findIdsByStatus(PostStatus.PUBLISHED)).thenReturn(List.of(11L));
        when(postRepository.findWithRelationsById(11L)).thenReturn(Optional.of(missingPost));
        when(documentRepository.findById(11L)).thenReturn(Optional.empty());
        when(documentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        int recovered = service.syncPending();

        assertEquals(1, recovered);
        ArgumentCaptor<PostSearchDocument> captor = ArgumentCaptor.forClass(PostSearchDocument.class);
        verify(documentRepository).save(captor.capture());
        assertEquals(11L, captor.getValue().getId());
        assertEquals(PostSearchDocumentService.STATUS_SYNCED, captor.getValue().getSyncStatus());
    }

    @Test
    void indexPost_rebuildsDocumentAndEmbeddingWhenRoomPriceChanges() {
        Post post = post(PostStatus.PUBLISHED, RoomStatus.AVAILABLE, HostelStatus.ACTIVE);
        when(postRepository.findWithRelationsById(10L)).thenReturn(Optional.of(post));
        when(documentRepository.findById(10L)).thenReturn(Optional.empty());
        when(documentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.indexPost(10L);

        ArgumentCaptor<PostSearchDocument> captor = ArgumentCaptor.forClass(PostSearchDocument.class);
        verify(documentRepository).save(captor.capture());
        PostSearchDocument existing = captor.getValue();
        String oldHash = existing.getContentHash();
        String oldDocument = existing.getDocument();
        assertTrue(oldDocument.contains("1500000"), oldDocument);

        // Giá phòng đổi → hash nội dung phải đổi và tài liệu phải được ghi lại.
        post.getRoom().setPrice(BigDecimal.valueOf(1_800_000));
        when(documentRepository.findById(10L)).thenReturn(Optional.of(existing));

        service.indexPost(10L);

        verify(documentRepository, times(2)).save(any());
        assertNotEquals(oldHash, existing.getContentHash());
        assertTrue(existing.getDocument().contains("1800000"), existing.getDocument());
        assertEquals(PostSearchDocumentService.STATUS_SYNCED, existing.getSyncStatus());
    }

    @Test
    void indexPost_marksInactiveWhenHiddenAndReactivatesOnRepublish() {
        Post post = post(PostStatus.PUBLISHED, RoomStatus.AVAILABLE, HostelStatus.ACTIVE);
        when(postRepository.findWithRelationsById(10L)).thenReturn(Optional.of(post));
        when(documentRepository.findById(10L)).thenReturn(Optional.empty());
        when(documentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.indexPost(10L);
        ArgumentCaptor<PostSearchDocument> captor = ArgumentCaptor.forClass(PostSearchDocument.class);
        verify(documentRepository).save(captor.capture());
        PostSearchDocument existing = captor.getValue();

        post.setStatus(PostStatus.HIDDEN);
        when(documentRepository.findById(10L)).thenReturn(Optional.of(existing));
        service.indexPost(10L);
        assertEquals(PostSearchDocumentService.STATUS_INACTIVE, existing.getSyncStatus());

        post.setStatus(PostStatus.PUBLISHED);
        service.indexPost(10L);
        assertEquals(PostSearchDocumentService.STATUS_SYNCED, existing.getSyncStatus());
    }

    @Test
    void deleteByPostId_removesDocumentOnlyWhenItExists() {
        when(documentRepository.existsById(10L)).thenReturn(true);

        service.deleteByPostId(10L);

        verify(documentRepository).deleteById(10L);
    }

    @Test
    void deleteByPostId_ignoresMissingDocument() {
        when(documentRepository.existsById(10L)).thenReturn(false);

        service.deleteByPostId(10L);

        verify(documentRepository, never()).deleteById(10L);
    }
}
