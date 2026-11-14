package rentalhub_be.controllers;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.stats.DashboardStatsResponse;
import rentalhub_be.dto.stats.OwnerStatsResponse;
import rentalhub_be.services.DashboardStatsService;

/**
 * Số liệu tổng quan cho dashboard: admin xem toàn hệ thống, chủ trọ xem
 * số liệu của riêng mình. FE polling nhẹ nên số tự cập nhật không cần reload.
 */
@RestController
@RequestMapping("/api/stats")
public class DashboardStatsController {

    private final DashboardStatsService dashboardStatsService;

    public DashboardStatsController(DashboardStatsService dashboardStatsService) {
        this.dashboardStatsService = dashboardStatsService;
    }

    /** Thống kê toàn hệ thống — dashboard admin. */
    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse<DashboardStatsResponse>> getAdminStats() {
        DashboardStatsResponse result = dashboardStatsService.getAdminStats();
        return ResponseEntity.ok(SuccessResponse.ok("Lấy thống kê hệ thống thành công", result));
    }

    /** Thống kê của riêng chủ trọ — dashboard owner. */
    @GetMapping("/owner")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SuccessResponse<OwnerStatsResponse>> getOwnerStats(Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        OwnerStatsResponse result = dashboardStatsService.getOwnerStats(principal.userId());
        return ResponseEntity.ok(SuccessResponse.ok("Lấy thống kê của bạn thành công", result));
    }
}
