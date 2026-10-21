package rentalhub_be.services;

import rentalhub_be.dto.hostels.CreateHostelRequest;
import rentalhub_be.dto.hostels.HostelResponse;
import rentalhub_be.dto.hostels.UpdateHostelLocationRequest;

public interface HostelService {

    HostelResponse createHostel(Long ownerId, CreateHostelRequest request);

    HostelResponse updateLocation(Long ownerId, Long hostelId, UpdateHostelLocationRequest request);
}
