package rentalhub_be.services;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.dto.contracts.CreateContractRequest;
import rentalhub_be.dto.contracts.RentalContractResponse;
import rentalhub_be.dto.contracts.UpdateContractRequest;
import rentalhub_be.dto.contracts.UpdateContractStatusRequest;
import rentalhub_be.entities.RentalContract;

public interface RentalContractService {

    RentalContractResponse createContract(Long ownerId, CreateContractRequest request);

    RentalContractResponse getOrCreateByRentalRequest(Long userId, String role, Long requestId);

    RentalContractResponse updateContract(Long ownerId, Long contractId, UpdateContractRequest request);

    RentalContractResponse updateContractStatus(
            Long ownerId, Long contractId, UpdateContractStatusRequest request);

    /**
     * Lịch sử thuê phòng: các hợp đồng đã kết thúc (COMPLETED/TERMINATED/CANCELLED),
     * chỉ xem không sửa. Owner thấy lịch sử của nhà trọ mình; renter thấy lịch sử
     * thuê của chính mình. Lọc theo từ khoá, trạng thái, khoảng thời gian và phòng.
     */
    PageResponse<RentalContractResponse> getRentalHistory(
            Long userId,
            String role,
            String keyword,
            Collection<String> statuses,
            LocalDate fromDate,
            LocalDate toDate,
            Long roomId,
            Pageable pageable);

    /** Toàn bộ hợp đồng theo một trạng thái (dùng bởi job tự động hóa hóa đơn). */
    java.util.List<rentalhub_be.entities.RentalContract> findByStatus(String status);

    /** Hợp đồng của một phòng theo các trạng thái (mới nhất trước). */
    java.util.List<rentalhub_be.entities.RentalContract> findByRoom_IdAndStatusIn(
            Long roomId, java.util.Collection<String> statuses);

    /** Hợp đồng của một chủ trọ theo các trạng thái (mới nhất trước). */
    List<RentalContract> findByOwner_IdAndStatusIn(
            Long ownerId, Collection<String> statuses);

    /** Hợp đồng ACTIVE của người thuê hiện tại — các phòng đang ở. */
    java.util.List<RentalContractResponse> getActiveContractsForRenter(Long renterId);

    /**
     * Toàn bộ hợp đồng thuê của người thuê (mới nhất trước), gồm cả phòng đang
     * thuê và lịch sử đã trả — dùng cho trang "Phòng của tôi".
     */
    List<RentalContractResponse> getMyContractsForRenter(Long renterId);
}
