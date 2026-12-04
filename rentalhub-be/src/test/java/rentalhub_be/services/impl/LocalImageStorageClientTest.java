package rentalhub_be.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalImageStorageClientTest {

    @TempDir
    Path tempDir;

    @Test
    void upload_writesFileAndReturnsPublicUrl() throws Exception {
        LocalImageStorageClient client = new LocalImageStorageClient(tempDir.toString(), "http://localhost:8080/");

        LocalImageStorageClient.StoredObject stored =
                client.upload("avatar/1", "avatar-1.jpg", new byte[] { 1, 2, 3 }, "image/jpeg");

        assertTrue(stored.url().startsWith("http://localhost:8080/uploads/avatar/1/"));
        assertTrue(stored.deleteReference().startsWith("local-storage://avatar/1/"));
        String relativePath = stored.deleteReference().substring("local-storage://".length());
        assertTrue(Files.exists(tempDir.resolve(relativePath)));
    }

    @Test
    void delete_removesStoredFile() throws Exception {
        LocalImageStorageClient client = new LocalImageStorageClient(tempDir.toString(), "http://localhost:8080");
        LocalImageStorageClient.StoredObject stored =
                client.upload("rooms/9", "room-9.jpg", new byte[] { 4, 5 }, "image/jpeg");

        client.delete(stored.deleteReference());

        String relativePath = stored.deleteReference().substring("local-storage://".length());
        assertFalse(Files.exists(tempDir.resolve(relativePath)));
    }

    @Test
    void delete_ignoresForeignReferences() {
        LocalImageStorageClient client = new LocalImageStorageClient(tempDir.toString(), "http://localhost:8080");

        client.delete("supabase-storage://bucket/file.jpg");
        client.delete(null);

        assertEquals(tempDir.toAbsolutePath().normalize(), client.rootDir());
    }
}
