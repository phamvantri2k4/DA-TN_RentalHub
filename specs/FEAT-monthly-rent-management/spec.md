# FEAT-monthly-rent-management - Quản lý thu tiền theo tháng

## 1. Problem and goal
Trang `/invoices` hiện hiển thị hóa đơn đã tồn tại theo nhóm trọ/phòng. Chủ trọ cần theo dõi công nợ theo tháng và ghi nhận các khoản thanh toán một phần mà không làm thay đổi hóa đơn hoặc lịch sử kỳ khác.

## 2. Users and use cases
- Chủ trọ chọn tháng, xem tổng tiền phải thu/đã thu/còn nợ, lọc và tìm phòng, mở chi tiết hoặc ghi nhận thanh toán.
- Người thuê tiếp tục xem danh sách và chi tiết hóa đơn của mình như hiện tại.

## 3. Scope
### 3.1 In scope
- Giao diện quản lý thu tiền theo tháng cho OWNER, phân trang, tìm kiếm, lọc theo trọ và trạng thái; bảng gọn nhóm theo nhà trọ.
- Thống kê tổng hợp và danh sách bao gồm phòng có hợp đồng hiệu lực trong kỳ, kể cả phòng chưa phát hành hóa đơn.
- Ghi nhận thu một phần/nhiều lần qua API hiện có; giới hạn không thu quá số dư còn lại và làm mới thống kê sau thành công.
- Giữ nguyên detail route và trải nghiệm danh sách/chi tiết của RENTER.
### 3.2 Out of scope
- Tạo hóa đơn tự động khi đổi tháng, sửa kỳ/hóa đơn cũ, schema Supabase (dự án dùng MySQL/Flyway), xuất PDF mới, thu vượt số dư, thay đổi header/navigation.
- Thay đổi quy tắc xác định kỳ thuê hiện có; backend phải dùng quy tắc hợp đồng hiện hành.

## 4. Functional requirements
- FR-1: OWNER có thể chọn tháng/năm; mặc định tháng hiện tại. Chuyển tháng, nút tháng hiện tại cập nhật cùng lúc KPI và dòng phòng; tháng khác không sửa dữ liệu lịch sử.
- FR-2: Hiển thị KPI tổng phòng cần thu/tổng phải thu, phòng đã trả/tổng đã thu, phòng chưa trả/tổng còn nợ, phòng quá hạn/tổng quá hạn và tiến độ thu. Một phòng thuộc đúng một trạng thái KPI: PAID khi invoice PAID; OVERDUE khi invoice OVERDUE (dù đã trả một phần); PARTIAL khi đã có SUCCESS payment nhưng chưa đủ và chưa quá hạn; UNPAID khi chưa có SUCCESS payment và invoice UNPAID; NO_INVOICE khi kỳ có hợp đồng hiệu lực mà chưa có invoice. PAID amount là tổng SUCCESS payment; balance là max(total - paid, 0). Tổng cần thu/tiến độ chỉ tính invoice đã phát hành có totalAmount; NO_INVOICE hiển thị riêng, không cộng tiền chưa có nguồn xác thực. PENDING_UTILITY/CANCELLED loại khỏi khoản cần thu; PENDING_UTILITY được trình bày riêng nếu có.
- FR-3: Danh sách OWNER nhóm theo trọ, có thể thu gọn; mỗi phòng/tháng một dòng với các thông tin yêu cầu. Population là hợp của (a) mỗi phòng có invoice của kỳ, kể cả contract lịch sử đã kết thúc và (b) mỗi phòng có contract ACTIVE giao tháng nhưng chưa có invoice. Nếu room có nhiều contracts/invoices kỳ đó: dùng đúng `resolveContractForPeriod` selection hiện hành (lọc eligible statuses; 1 ACTIVE ưu tiên; >1 ACTIVE là conflict; nếu không active thì max StartDate rồi id); nếu invoice thuộc contract được chọn thì hiện invoice đó, nếu không có invoice thì NO_INVOICE chỉ khi selected contract ACTIVE. Invoice không thuộc contract được chọn không tạo dòng trùng. Hợp đồng ACTIVE giao tháng theo YearMonth [StartDate, EndDate] inclusive, end null không giới hạn.
- FR-4: Lọc theo từ khóa tên người thuê/mã phòng, trọ và trạng thái; tab tất cả/đã thanh toán/chưa thanh toán/một phần/quá hạn/chưa tạo hóa đơn; xóa bộ lọc.
- FR-5: OWNER ghi nhận một hoặc nhiều lần thanh toán với số tiền dương không vượt số dư, phương thức, ngày và ghi chú. Backend hiện hữu lưu từng bản ghi thanh toán, kiểm tra quyền sở hữu và cập nhật trạng thái; UI không tự mô phỏng giao dịch.
- FR-6: Mở chi tiết hóa đơn qua route hiện có; xem các khoản phí và lịch sử thanh toán hiện có. Trạng thái/invoice semantics được giữ tương thích API.
- FR-7: RENTER giữ nguyên danh sách, lọc, phân trang, detail và quyền truy cập hiện có.
- FR-8: Giao diện responsive; có loading, lỗi có thể thử lại, empty state; bảng có dạng cuộn ngang hoặc hàng chuyển bố cục trên màn nhỏ.

## 5. Acceptance criteria
- AC-1 (FR-1): Vào `/invoices` với vai trò OWNER chọn tháng hiện tại; tháng hiển thị đúng. Chuyển tháng hoặc chọn tháng hiện tại gọi lại dữ liệu với kỳ tương ứng, không gọi create invoice.
- AC-2 (FR-2): Với fixtures: PAID total 100/paid 100; UNPAID 100/0; OVERDUE 100/partial paid 20; PARTIAL non-overdue 100/paid 20; NO_INVOICE; PENDING_UTILITY và CANCELLED, KPI có 5 phòng cần thu (4 invoice + NO_INVOICE); paid 1/100; unpaid 1/100; overdue 1/80; partial 1/80; total issued due 400, paid 140, outstanding 260, collection 35%. NO_INVOICE, PENDING_UTILITY, CANCELLED không vào tổng tiền cần thu. Mỗi phòng thuộc đúng một bucket.
- AC-3 (FR-3): Với tháng 11/2026, ACTIVE start 2026-11-30/end null và ACTIVE end 2026-11-01 được đưa vào; start 2026-12-01/end 2026-10-31 không. Một invoice của contract COMPLETED kỳ này vẫn tạo đúng một dòng. Hai contracts cùng room, một ACTIVE và một COMPLETED, chỉ dòng ACTIVE được chọn; hai ACTIVE phủ cùng kỳ trả HTTP 409 `INVOICE_CONTRACT_CONFLICT`. Mỗi hostel group thu gọn/mở; invoiceId mở đúng chi tiết; NO_INVOICE không có thao tác thu/chi tiết.
- AC-4 (FR-4): Với rows `P101/An/Trọ A/PAID`, `P102/Bình/Trọ A/UNPAID`, `P201/An/Trọ B/PARTIAL`, `P202/Chi/Trọ B/OVERDUE`, `P203/Dũng/Trọ B/NO_INVOICE`, `P204/Em/Trọ B/PENDING_UTILITY`: keyword `An` trả P101,P201; hostel A trả P101,P102; status UNPAID trả P102; kết hợp hostel B+keyword An trả P201; tab NO_INVOICE trả P203; tab ALL trả cả sáu. Clear trả tất cả sáu và giữ tháng đã chọn.
- AC-5 (FR-5): Thanh toán hợp lệ gọi `POST /api/invoices/{invoiceId}/payments` với amount, paymentMethod, transactionDate, note; xác nhận UI dùng response/reload authoritative. Amount <= 0 hoặc > số dư không được gửi; API lỗi giữ dữ liệu cũ và báo lỗi. Nếu hai khoản đồng thời vượt tổng dư nợ, locking hiện tại tuần tự hóa; request sau nhận HTTP 400 `PAYMENT_INVALID_AMOUNT` và invoice/payment ledger chỉ phản ánh khoản thành công đầu tiên. Mã tham chiếu trùng trả HTTP 409 `PAYMENT_DUPLICATE`.
- AC-6 (FR-6): Chi tiết tiếp tục mở `GET /api/invoices/{invoiceId}` và payment history dùng endpoint hiện tại; không mất các khoản phí/lịch sử có trong response.
- AC-7 (FR-7): Với RENTER, component gọi `invoiceList({page:0,size:12,status:null})`, hiển thị invoice response như flow trước, không gọi monthly owner endpoint, không hiển thị KPI/thu tiền và link `/invoices/21` vẫn điều hướng detail.
- AC-8 (FR-8): Loading/error/empty từng có test xác nhận; tại 1280px bảng hiển thị đủ 9 cột không cuộn ngang; tại 768px và 375px bảng cuộn ngang trong container có nhãn truy cập; controls tháng/search/status hiển thị. `npm run build` pass.

## 6. Data and API contract
- Nền tảng persistence là MySQL qua Flyway, không thấy Supabase trong invoice flow.
- Hiện có `GET /api/invoices?status&roomId&page&size`, `GET /api/invoices/debts`, `GET /api/invoices/{invoiceId}`, `GET /api/invoices/{invoiceId}/payments`, và `POST /api/invoices/{invoiceId}/payments`.
- RecordPaymentRequest gồm `amount`, `paymentMethod`, `transactionDate`, `note`, `transactionReference`; payment history là persisted trong UtilityBillPayments. Cần xác minh giá trị paymentMethod được backend chấp nhận.
- Invoice list API hiện chỉ phân trang các hóa đơn đã tồn tại; cần endpoint OWNER `GET /api/invoices/monthly-management` nhận `periodMonth` int 1..12, `periodYear` int 2000..2200, `page` int >=0 default 0, `size` int 1..100 default 25, nullable `hostelId` positive long, nullable trimmed `keyword` max 100 (case-insensitive substring room name/renter full name), nullable `status` (`ALL|PAID|UNPAID|PARTIAL|OVERDUE|NO_INVOICE|PENDING_UTILITY|CANCELLED`; missing/ALL all). Response: `{periodMonth:int,periodYear:int,page:int,size:int,totalRows:long,totalPages:int,summary:{roomCount:int,totalDue:decimal,paidRoomCount:int,paidAmount:decimal,unpaidRoomCount:int,unpaidAmount:decimal,partialRoomCount:int,partialBalance:decimal,overdueRoomCount:int,overdueBalance:decimal,noInvoiceRoomCount:int,collectionPercent:decimal,pendingUtilityRoomCount:int},rows:[{hostelId:long,hostelName:string,hostelAddress:string|null,roomId:long,roomName:string,renterName:string|null,rentAmount:decimal|null,invoiceId:long|null,totalAmount:decimal|null,paidAmount:decimal,balance:decimal,dueDate:date|null,status:PAID|UNPAID|PARTIAL|OVERDUE|NO_INVOICE|PENDING_UTILITY|CANCELLED}]}`. Rows paginate room-month records before frontend grouping; `totalRows` counts records; stable order hostelName,roomName,roomId. Summary covers complete filtered population, not current page. Each row uses chosen contract by existing `resolveContractForPeriod`; invoices on non-selected contracts are excluded. `NO_INVOICE` only for selected ACTIVE contract. CANCELLED remains a zero-balance historical row and is excluded from KPI due; ALL includes it.
- Thu tiền phải xác nhận service hiện tại khóa invoice/kiểm tra dư nợ, idempotency/concurrency và cập nhật PAID/OVERDUE semantics; nếu thiếu kiểm soát, bổ sung kiểm tra backend nguyên tử trước khi giao diện cung cấp action.
- Một phòng không có invoice có trạng thái `NO_INVOICE`, không giả lập InvoiceStatus. Chưa có nguồn dữ liệu trực tiếp cho Internet/other fee trong invoice entity; detail chỉ render breakdown thực sự có trong response.

## 7. UI/UX behaviour
- OWNER: header gọn, month/year picker; 4 KPI cards; progress; filters; dense hostel table. Filter/status contract and response schema are defined in §6. KPI summary recalculates on every filter change and remains independent of page.
- Thu tiền mở dialog có thông tin invoice thật, còn nợ, số tiền nhận, phương thức, ngày, ghi chú; nút xác nhận disable khi invalid/loading. Sau thành công cập nhật dữ liệu tháng và KPI.
- RENTER tiếp tục sử dụng flow hiện tại.

## 8. Edge cases and error handling
- Tháng không có hợp đồng/phòng cần thu: KPI zero và empty state; nếu không có invoice nhưng hợp đồng active, các phòng hiện trạng thái NO_INVOICE.
- NO_INVOICE chỉ tạo cho selected ACTIVE contract; invoice lịch sử của contract selected có thể hiện khi contract đã kết thúc; invoice gắn với contract khác selection không tạo row trùng. CANCELLED rows không thể thu.
- PENDING_UTILITY/CANCELLED không được tính là hóa đơn có thể thu; UI phân loại rõ và không cho action thu.
- Lỗi API/thanh toán không hiển thị thành công giả; cho retry; đổi filter/tháng nhanh phải bỏ qua response cũ.
- Payment đồng thời: khóa invoice hiện tại tuần tự hóa; nếu khoản thứ hai vượt balance còn lại trả HTTP 400 `PAYMENT_INVALID_AMOUNT`, không ghi payment thứ hai; duplicate transaction reference trả HTTP 409 `PAYMENT_DUPLICATE`.
- OWNER chỉ đọc phòng/hóa đơn thuộc mình; RENTER không gọi endpoint tổng hợp OWNER.

## 9. Reuse plan
- Angular component `rentalhub-fe/src/app/invoices/invoice-list/`, shared CSS `invoice-shared.css`, DropdownComponent, `InvoiceDetailComponent`, Invoice model, HttpService.
- Backend InvoiceDetailController/InvoiceController, InvoiceService/Impl, InvoiceRepository, InvoiceMapper, UtilityBillPayment entity/repository và contract/room/hostel repositories.
- Giữ payment history và create-invoice idempotency/unique constraint hiện có; thêm endpoint DTO/repository query chỉ khi API hiện tại không đủ.

## 10. Non-functional requirements
- Không truy cập dữ liệu ngoài quyền owner/renter; mọi tổng hợp lọc theo principal ở backend.
- Đọc danh sách/statistics không side effect; tổng hợp tiền dùng BigDecimal ở backend.
- Không làm thay đổi route/API người thuê; không tạo dữ liệu giả hoặc tự phát hành invoice.
- Có test cho kỳ, status bucket, tổng tiền, permission và overpayment/concurrency.

## 11. Test and verification plan
- Backend service/controller tests cho dữ liệu kỳ, phân quyền, phòng thiếu invoice, tổng tiền, thanh toán từng phần và vượt số dư.
- Frontend unit tests cho month navigation, dashboard totals, filters/tabs, NO_INVOICE, payment validation/refresh và RENTER regression.
- `mvn -q verify` trong rentalhub-be; `npm run build` và invoice list spec trong rentalhub-fe.

## 12. Open questions and assumptions
- Giả định kỳ UI là tháng lịch; selection theo `InvoiceServiceImpl.resolveContractForPeriod` / `contractCoversPeriod`; NO_INVOICE chỉ cho selected ACTIVE contract.
- Thu tiền không thể áp dụng cho phòng chưa phát hành hóa đơn; giao diện không tự tạo hóa đơn.
- Người dùng yêu cầu dữ liệu hiện tại, nên payment method giữ theo enum/service hiện hành thay vì tự thêm phương thức mới.
- `RoomTenantAssignments` là người thuê nhập tay riêng, không có invoice/payment foreign key; monthly billing rows dựa trên RentalContracts như hệ thống invoice hiện tại, không gộp assignment tenant vào danh sách hợp đồng. Không có schema Supabase, dùng MySQL/Flyway.
