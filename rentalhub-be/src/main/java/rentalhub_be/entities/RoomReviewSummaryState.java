package rentalhub_be.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Cached narrative only; review and rating data remain authoritative in Reviews. */
@Entity
@Table(name = "RoomReviewSummaryStates")
@Getter
@Setter
@NoArgsConstructor
public class RoomReviewSummaryState {

    @Id
    @Column(name = "RoomId")
    private Long roomId;

    @Column(name = "Summary", columnDefinition = "TEXT")
    private String summary;

    @Column(name = "PositiveAspectsJson", columnDefinition = "JSON")
    private String positiveAspectsJson;

    @Column(name = "NegativeAspectsJson", columnDefinition = "JSON")
    private String negativeAspectsJson;

    @Column(name = "AspectStatisticsJson", columnDefinition = "JSON")
    private String aspectStatisticsJson;

    @Column(name = "Status", nullable = false, length = 20)
    private String status;

    @Column(name = "SourceReviewCount", nullable = false)
    private Long sourceReviewCount;

    @Column(name = "LastSummarizedAt")
    private LocalDateTime lastSummarizedAt;

    @Column(name = "LastError", length = 500)
    private String lastError;
}
