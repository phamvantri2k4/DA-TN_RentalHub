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
}
