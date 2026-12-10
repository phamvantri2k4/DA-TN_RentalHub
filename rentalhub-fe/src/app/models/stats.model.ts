/** Kỳ báo cáo dashboard: `to` là ngày cuối cùng được tính (bao gồm). */
export interface ReportPeriod {
  from: string;
  to: string;
}

/** Một cột doanh thu theo tháng (`month` dạng yyyy-MM). */
export interface MonthlyRevenuePoint {
  month: string;
  collected: number;
  invoiced: number;
}

/** Số liệu dashboard chỉ tính trong kỳ báo cáo đang chọn. */
export interface ReportStats {
  period: ReportPeriod;
  collectedAmount: number;
  invoicedAmount: number;
  outstandingAmount: number;
  paidInvoices: number;
  unpaidInvoices: number;
  overdueInvoices: number;
  newContracts: number;
  newRentalRequests: number;
  newUsers: number;
  previousCollectedAmount: number;
  previousInvoicedAmount: number;
  previousNewContracts: number;
  previousNewRentalRequests: number;
  previousNewUsers: number;
  monthlyRevenue: MonthlyRevenuePoint[];
}

/** Bộ chỉ số dashboard admin — trả về từ GET /api/stats/admin. */
export interface DashboardStats {
  users: {
    total: number;
    active: number;
    locked: number;
    admins: number;
    owners: number;
    renters: number;
    newThisMonth?: number;
  };
  rooms: {
    total: number;
    available: number;
    rented: number;
    unavailable: number;
  };
  listings: {
    total: number;
    pendingReview: number;
    published: number;
    rented: number;
    hidden: number;
    rejected: number;
  };
  contracts: {
    total: number;
    draft: number;
    pendingSignature: number;
    active: number;
    completed: number;
    cancelled: number;
    terminated: number;
  };
  payments: {
    pendingInvoices: number;
    unpaidInvoices: number;
    paidInvoices: number;
    overdueInvoices: number;
    collectedAmount: number;
    outstandingAmount: number;
  };
  report?: ReportStats;
}

/** Bộ chỉ số dashboard chủ trọ — trả về từ GET /api/stats/owner. */
export interface OwnerStats {
  hostels: number;
  rooms: number;
  availableRooms: number;
  rentedRooms: number;
  unpublishedListings: number;
  publishedListings: number;
  activeContracts: number;
  pendingRentalRequests: number;
  outstandingInvoices: number;
  collectedPayments: number;
  report?: ReportStats;
}