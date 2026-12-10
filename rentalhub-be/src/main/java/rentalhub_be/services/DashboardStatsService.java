package rentalhub_be.services;

import java.time.LocalDate;
import rentalhub_be.dto.stats.DashboardStatsResponse;
import rentalhub_be.dto.stats.OwnerStatsResponse;

/**
 * Thống kê tổng quan cho dashboard: một bộ cho admin (toàn hệ thống),
 * một bộ cho chủ trọ (chỉ dữ liệu của owner đó).
 */
public interface DashboardStatsService {

    /** Thống kê toàn hệ thống — chỉ ADMIN (kỳ mặc định: tháng hiện tại). */
    DashboardStatsResponse getAdminStats();

    /** Thống kê toàn hệ thống trong kỳ báo cáo [from, to]. */
    DashboardStatsResponse getAdminStats(LocalDate from, LocalDate to);

    /** Thống kê của riêng chủ trọ — chỉ OWNER (kỳ mặc định: tháng hiện tại). */
    OwnerStatsResponse getOwnerStats(Long ownerId);

    /** Thống kê của riêng chủ trọ trong kỳ báo cáo [from, to]. */
    OwnerStatsResponse getOwnerStats(Long ownerId, LocalDate from, LocalDate to);
}
