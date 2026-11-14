package rentalhub_be.services;

import rentalhub_be.dto.stats.DashboardStatsResponse;
import rentalhub_be.dto.stats.OwnerStatsResponse;

/**
 * Thống kê tổng quan cho dashboard: một bộ cho admin (toàn hệ thống),
 * một bộ cho chủ trọ (chỉ dữ liệu của owner đó).
 */
public interface DashboardStatsService {

    /** Thống kê toàn hệ thống — chỉ ADMIN. */
    DashboardStatsResponse getAdminStats();

    /** Thống kê của riêng chủ trọ — chỉ OWNER. */
    OwnerStatsResponse getOwnerStats(Long ownerId);
}
