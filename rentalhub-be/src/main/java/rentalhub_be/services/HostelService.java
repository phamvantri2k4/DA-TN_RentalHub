package rentalhub_be.services;

import org.springframework.data.domain.Pageable;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.dto.hostels.CreateHostelRequest;
import rentalhub_be.dto.hostels.HostelResponse;
import rentalhub_be.dto.hostels.UpdateHostelLocationRequest;
import rentalhub_be.dto.hostels.UpdateHostelRequest;
import rentalhub_be.dto.hostels.UpdateHostelStatusRequest;

public interface HostelService {

    HostelResponse createHostel(Long ownerId, CreateHostelRequest request);

    HostelResponse updateLocation(Long ownerId, Long hostelId, UpdateHostelLocationRequest request);

    PageResponse<HostelResponse> getMyHostels(Long ownerId, String keyword, Pageable pageable);

    HostelResponse getMyHostel(Long ownerId, Long hostelId);

    HostelResponse updateHostel(Long ownerId, Long hostelId, UpdateHostelRequest request);

    HostelResponse updateHostelStatus(Long ownerId, Long hostelId, UpdateHostelStatusRequest request);

    void deleteHostel(Long ownerId, Long hostelId);
}
