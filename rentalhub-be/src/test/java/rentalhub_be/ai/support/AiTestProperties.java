package rentalhub_be.ai.support;

import rentalhub_be.ai.config.AiSearchProperties;

/** Cấu hình AI Search mặc định cho test — bám sát giá trị mặc định trong application.properties. */
public final class AiTestProperties {

    private AiTestProperties() {
    }

    public static AiSearchProperties defaults() {
        return new AiSearchProperties(
                "local-hash", 256, "local-hash-v1", "", "", 8000,
                false, false, false, "", "", "", 12000,
                false, "https://photon.komoot.io/api", 6000, 30, 2, 500,
                300, 6, 24, 50.0, 300_000L, 60_000L);
    }
}
