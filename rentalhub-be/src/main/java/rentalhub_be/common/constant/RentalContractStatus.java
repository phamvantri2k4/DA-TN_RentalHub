package rentalhub_be.common.constant;

import java.util.List;

public final class RentalContractStatus {

    private RentalContractStatus() {
    }

    public static final String DRAFT = "DRAFT";
    public static final String PENDING_SIGNATURE = "PENDING_SIGNATURE";
    public static final String ACTIVE = "ACTIVE";
    public static final String COMPLETED = "COMPLETED";
    public static final String CANCELLED = "CANCELLED";
    public static final String TERMINATED = "TERMINATED";

    public static final List<String> ALL = List.of(
            DRAFT, PENDING_SIGNATURE, ACTIVE, COMPLETED, CANCELLED, TERMINATED);
}
