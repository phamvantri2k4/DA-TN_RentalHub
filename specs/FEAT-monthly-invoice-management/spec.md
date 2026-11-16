# FEAT-monthly-invoice-management - Quản lý thu tiền theo tháng

## 1. Problem and goal

`/invoices` hiện chủ yếu liệt kê hóa đơn đã tồn tại, nên chủ trọ không có một bảng thu tiền theo kỳ để thấy phòng chưa lập hóa đơn, số đã thu/còn nợ và ghi nhận các lần thu một phần. Thiết kế lại màn OWNER thành trung tâm thu tiền tháng; giữ luồng hóa đơn hiện có cho RENTER.

## 2. Users and use cases

- OWNER chọn kỳ, theo dõi tiến độ và các khoản phải thu theo nhà trọ/phòng, tìm/lọc phòng, ghi nhận một lần thu (có thể thu một phần), mở chi tiết và lịch sử.
- RENTER tiếp tục xem danh sách hóa đơn, lọc trạng thái, phân trang và mở chi tiết/lịch sử như hiện nay.

## 3. Scope

### 3.1 In scope

- Màn `/invoices` riêng theo role: OWNER dùng kỳ tháng; RENTER giữ nội dung và hành vi danh sách hiện tại.
- OWNER nhận được cả phòng đủ điều kiện nhưng chưa có hóa đơn trong kỳ, cũng như hóa đơn đã lập.
- Điều hướng tháng, KPI/trạng thái, tiến độ, nhóm theo nhà trọ, tìm kiếm/lọc/phân trang, ghi nhận thu một phần, chi tiết và lịch sử.
- API tổng hợp tháng có phân quyền theo OWNER hiện tại.

### 3.2 Out of scope

- Thay đổi cách tính hóa đơn, phát hành/gửi email, chốt điện nước, chính sách đủ điều kiện hợp đồng hoặc tạo hóa đơn tự động.
- Sinh hóa đơn hàng loạt: hàng chưa có hóa đơn chỉ được nhận diện; nếu cần tạo, dùng flow tạo hóa đơn theo phòng hiện có.
- Thay đổi API/UX RENTER hoặc cách renter thanh toán QR.
- Xóa/sửa giao dịch đã ghi nhận, hoàn tiền, hoặc thêm trạng thái lưu trữ `PARTIAL`.
- Thay đổi schema dữ liệu chỉ để lưu KPI; trạng thái partial được suy ra từ ledger thanh toán.

## 4. Functional requirements

- **FR-1 — Vai trò và bảo toàn RENTER.** `/invoices` phân nhánh theo role. OWNER tải màn quản lý tháng; RENTER tiếp tục gọi danh sách hóa đơn hiện tại với status/page/size và điều hướng chi tiết như trước.
- **FR-2 — Điều hướng kỳ và tổng hợp.** OWNER mặc định tháng hiện tại theo Clock/timezone server (cùng nguồn ngày backend), có nút tháng trước/sau và nhãn tháng/năm. Khi đổi kỳ, tải lại KPI và bảng; không cho điều hướng sau tháng server hiện tại. API phải trả cả phòng đủ điều kiện chưa có invoice.
- **FR-3 — KPI và tiến độ.** Hiển thị tổng phòng đủ điều kiện, số đã lập hóa đơn và tỷ lệ tiến độ; các bucket PAID, UNPAID, PARTIAL, OVERDUE thể hiện cả số hóa đơn/phòng và số tiền tương ứng.
- **FR-4 — Bảng nhóm và cột.** Dữ liệu nhóm theo hostel, rồi theo phòng; mỗi phòng một hàng cho kỳ được chọn, sắp xếp hostel theo tên, phòng theo tên. Có đúng 9 cột theo thứ tự tại mục 7. Dòng chưa có invoice vẫn hiện; có thao tác dẫn sang flow tạo hóa đơn phòng/kỳ hiện hữu.
- **FR-5 — Lọc và tìm.** Có lọc trạng thái, hostel và tìm kiếm tên phòng/người thuê. Thay đổi điều kiện đặt page về 0; tìm kiếm chỉ gửi request sau 300ms không gõ mới. Tất cả điều kiện lọc áp dụng đồng thời.
- **FR-6 — Phân trang.** Server phân trang bảng, size mặc định 20 và tối đa 100. KPI vẫn là tổng trên toàn tập kết quả sau hostel/search/status filter, không chỉ trang hiện hành. Kết quả ổn định theo hostelName, roomName, roomId.
- **FR-7 — Thu tiền một phần/đủ.** OWNER có thể mở modal từ hàng có hóa đơn UNPAID hoặc OVERDUE và số dư dương. Modal hiển thị tổng tiền, đã thu, còn nợ; nhập amount bắt buộc >0 và không vượt còn nợ, payment method bắt buộc (CASH, BANK_TRANSFER, VNPAY, OTHER), ngày giao dịch tùy chọn mặc định hôm nay, ghi chú tối đa 500 ký tự và mã tham chiếu tùy chọn tối đa 191 ký tự. Thành công đóng modal, làm mới kỳ và lịch sử/chi tiết liên quan. Không bật thu với PENDING_UTILITY, PAID, CANCELLED hoặc invoice không có số dư.
- **FR-8 — Chi tiết/lịch sử.** Chọn hàng mở route chi tiết hóa đơn hiện có. OWNER xem payment history cho invoice; nếu chưa có invoice thì thao tác chi tiết/thu bị ẩn, chỉ có thao tác tạo hóa đơn. RENTER tiếp tục xem chi tiết và lịch sử được phép.
- **FR-9 — Trạng thái giao diện.** Có loading ban đầu và khi tải lại, empty kỳ không có phòng phù hợp, empty filter không có kết quả, lỗi tải có nút thử lại; lỗi ghi thu hiển thị ngay trong modal và giữ lại dữ liệu nhập. Trạng thái lỗi tải KPI/bảng không được trình bày như số liệu 0 hợp lệ.

## 5. Acceptance criteria

- **AC-1 (FR-1):** Test frontend xác nhận OWNER gọi endpoint tổng hợp tháng; RENTER tiếp tục gọi `invoiceList` và vẫn có lọc trạng thái, phân trang, link chi tiết.
- **AC-2 (FR-2):** Với Clock server cố định 2026-03-15, lần tải đầu yêu cầu `year=2026&month=3`; tháng trước yêu cầu tháng 2; tháng sau bị vô hiệu. Timezone Clock server xác định tháng mặc định khi qua ranh giới tháng. Chọn kỳ mới thay toàn bộ dữ liệu tháng cũ.
- **AC-3 (FR-3):** Fixture 5 phòng đủ điều kiện: 1 invoice PAID 100, 1 UNPAID chưa thu 100, 1 invoice UNPAID đã thu 30/còn 70, 1 OVERDUE còn 50, 1 không invoice. Kết quả KPI: eligible=5, invoiced=4, progress=80%, PAID count/amount=1/100, UNPAID=1/100, PARTIAL=1/70, OVERDUE=1/50. Không tính CANCELLED/PENDING_UTILITY vào bốn bucket này; invoice đó vẫn tính invoiced.
- **AC-4 (FR-4):** Với fixture nhiều hostel, hàng được lồng nhóm đúng hostel; mỗi row chứa đúng 9 cột theo thứ tự: **Nhà trọ / Phòng / Người thuê / Tiền thuê / Điện nước / Tổng hóa đơn / Đã thu / Còn nợ / Trạng thái-hành động**. Phòng chưa có invoice hiển thị `—` cho số tiền invoice, trạng thái “Chưa lập”, và link tạo hóa đơn truyền đúng roomId, month, year. Subtotal hostel bằng tổng remainingAmount của rows UNPAID/PARTIAL/OVERDUE; không cộng PAID, NOT_ISSUED, PENDING_UTILITY hoặc CANCELLED.
- **AC-5 (FR-5):** Với rows P101/An/Trọ A/PAID, P102/Bình/Trọ A/UNPAID, P201/An/Trọ B/PARTIAL, P202/Chi/Trọ B/OVERDUE, P203/Dũng/Trọ B/NOT_ISSUED, P204/Em/Trọ B/PENDING_UTILITY: keyword An trả P101,P201; hostel A trả P101,P102; UNPAID trả P102; hostel B + keyword An trả P201; NOT_ISSUED trả P203; ALL trả cả sáu. ALL eligible=invoiced+NOT_ISSUED; invoiced includes all invoices; money only sums 4 buckets. Bucket filters restrict counts/amounts to that bucket; NOT_ISSUED money/progress=0, eligible=count no-invoice, invoiced=0; PENDING_UTILITY/CANCELLED eligible/invoiced count matching rows, money/progress=0. Frontend debounce 300ms and resets page on filter change.
- **AC-6 (FR-6):** Với 45 hàng phù hợp và size=20, pages lần lượt trả 20/20/5 hàng với tổng KPI không đổi; page ngoài phạm vi được trả content rỗng và metadata hợp lệ; size ngoài 1..100 bị validation 400. Test xác nhận thứ tự ổn định khi tên trùng.
- **AC-7 (FR-7):** Component test xác nhận submit đúng request và làm mới dữ liệu. Service tests xác nhận ghi 30 trên tổng 100 tạo paidAmount=30, remaining=70, vẫn trạng thái UNPAID (UI phân nhóm PARTIAL); ghi tiếp 70 chuyển PAID; amount 0, âm, vượt dư, tham chiếu trùng, sai method và trạng thái không đủ điều kiện bị từ chối; request song song không thể thu vượt dư.
- **AC-8 (FR-8):** OWNER mở invoice detail và gọi `/api/invoices/{id}/payments`; RENTER vẫn mở được detail/history của invoice thuộc mình. OWNER khác và RENTER khác bị 403; invoice không tồn tại trả 404. Không có link chi tiết invoice cho row chưa lập.
- **AC-9 (FR-9):** Component tests kiểm tra loading, empty kỳ, empty filter, lỗi tổng hợp với retry, lỗi payment trong modal giữ giá trị nhập, và loading không cho submit lặp. API lỗi permission hiển thị lỗi truy cập thay vì danh sách rỗng.

## 6. Data and API contract

Backend là Spring Boot/MySQL/Flyway (không Supabase). Success payload dùng `SuccessResponse`; danh sách phân trang theo `PageResponse`. Mặc định tháng lấy từ Clock/timezone server.

### Endpoint mới

`GET /api/invoices/monthly?year={YYYY}&month={1..12}&status={ALL|PAID|UNPAID|PARTIAL|OVERDUE|NOT_ISSUED|PENDING_UTILITY|CANCELLED}&hostelId={optional}&search={optional}&page={0-based}&size={1..100}`

- `@PreAuthorize("hasRole('OWNER')")`; ownerId lấy từ `AuthPrincipal`, không nhận ownerId từ query. Mọi query phải giới hạn đúng các hostel/phòng/hợp đồng của owner.
- `year`, `month` bắt buộc và hợp lệ; mặc định status=ALL, page=0, size=20. `search` trim; chuỗi rỗng tương đương không search; match substring không phân biệt hoa thường trong roomName/renterName. Status không hợp lệ, kỳ không hợp lệ, page âm hoặc size ngoài khoảng trả lỗi validation HTTP 400 theo error envelope hiện hành. Hostel không thuộc owner trả 403 (không tiết lộ dữ liệu).
- Response: `SuccessResponse<MonthlyInvoiceManagementResponse>`, có `{ periodYear, periodMonth, summary, page }`. `summary`: `{ eligibleRoomCount, invoicedCount, progressPercent, paidCount, paidAmount, unpaidCount, unpaidAmount, partialCount, partialAmount, overdueCount, overdueAmount }`. `page` là `PageResponse<MonthlyInvoiceRow>` sau lọc và phân trang. Bucket amount là số tiền còn phải thu, trừ PAID bucket dùng tổng amount đã thanh toán; tiền dùng decimal scale 2. Summary tính trên tập sau period/owner/hostel/search/status filters, trước pagination. ALL eligible=invoiced+NOT_ISSUED; invoiced tính mọi invoice, nhưng tiền chỉ 4 bucket. Bucket filter chỉ giữ bucket tương ứng; NOT_ISSUED có progress/money 0, eligible=count no-invoice, invoiced=0; PENDING_UTILITY/CANCELLED có eligible/invoiced tương ứng, tiền/progress 0.
- `MonthlyInvoiceRow`: `{ roomId, roomName, hostelId, hostelName, renterId, renterName, contractId, invoice: InvoiceResponse|null, rentAmount, electricityAmount, waterAmount, totalAmount, paidAmount, remainingAmount, collectionStatus }`. Với invoice null, trường invoice totals = null, `paidAmount=0`, `remainingAmount=0`, `collectionStatus=NOT_ISSUED`; giá trị `rentAmount` từ contract. Có thể null renter/contract chỉ khi kỳ đủ điều kiện phòng nhưng không có renter contract phù hợp? Theo quy tắc chọn dưới đây không đưa phòng không có contract vào eligible set.
- Invoice amounts lấy từ invoice snapshot; `paidAmount` là tổng các payment `SUCCESS` của invoice, `remainingAmount=max(totalAmount-paidAmount,0)`. PENDING_UTILITY và CANCELLED không thuộc KPI 4 bucket; status tương ứng vẫn trả như lifecycle status của invoice và có filter riêng.
- `progressPercent = invoicedCount / eligibleRoomCount * 100`, 0 khi eligibleRoomCount=0, làm tròn số nguyên gần nhất. Invoice tồn tại, kể cả PENDING_UTILITY/CANCELLED, được tính là invoiced trong ALL/lifecycle filter.

### Tập phòng/hợp đồng và lựa chọn hợp đồng

- Eligible room là phòng thuộc owner có hợp đồng trong `INVOICE_ELIGIBLE_CONTRACT_STATUSES` (ACTIVE, PENDING_SIGNATURE, DRAFT, COMPLETED, TERMINATED), khoảng tháng hợp đồng giao với tháng xem (`StartDate` không sau tháng; `EndDate` null hoặc không trước tháng), tương thích quy tắc `contractCoversPeriod` hiện tại. Không lấy phòng trống/không có hợp đồng phù hợp.
- Một row/phòng/kỳ. Nếu có một ACTIVE bao phủ kỳ, chọn hợp đồng đó; nếu nhiều ACTIVE bao phủ kỳ, không tự chọn và endpoint trả lỗi CONFLICT tương ứng `INVOICE_CONTRACT_CONFLICT`; nếu không có ACTIVE, chọn hợp đồng bao phủ có StartDate mới nhất, rồi id lớn nhất — khớp `resolveContractForPeriod` hiện tại. Invoice lookup theo contractId + billing year/month.
- Đây là danh sách phòng đủ điều kiện để quản lý thu của kỳ, không phải danh sách mọi phòng vật lý. Không tự tạo invoice khi API đọc.

### Thanh toán và APIs tái sử dụng

- Ghi thanh toán: `POST /api/invoices/{invoiceId}/payments` hiện có; body `RecordPaymentRequest { amount: decimal > 0, paymentMethod: CASH|BANK_TRANSFER|VNPAY|OTHER, transactionDate?: YYYY-MM-DD, note?: string<=500, transactionReference?: string<=191 }`. Response hiện có `InvoicePaymentHistoryResponse { invoiceId,totalAmount,paidAmount,remainingAmount,payments[] }`.
- Backend hiện khóa invoice, chống amount vượt nợ và duplicate transaction reference; một khoản thanh toán một phần được lưu ledger, trạng thái invoice vẫn UNPAID/OVERDUE cho tới khi đủ (OVERDUE có thể được trạng thái hóa đơn giữ theo automation hiện hữu; UI bucket PARTIAL ưu tiên nếu paidAmount>0 và remainingAmount>0). Đủ nợ chuyển PAID.
- Chi tiết `GET /api/invoices/{invoiceId}` và history `GET /api/invoices/{invoiceId}/payments` được giữ nguyên, access theo owner/renter contract hiện tại.
- Existing `GET /api/invoices` và `GET /api/invoices/debts` không cần đổi contract; endpoint mới chỉ phục vụ OWNER.

## 7. UI/UX behaviour (if applicable)

- OWNER: đầu khu vực gồm title “Thu tiền”, bộ chọn tháng/năm với prev/next, KPI và thanh tiến độ; sau đó search và filters; dưới cùng là sections hostel, mỗi hostel hiển thị tên và tổng còn phải thu = tổng remainingAmount của UNPAID/PARTIAL/OVERDUE rows, bảng dense 9 cột đã nêu.
- Row chưa invoice: hiển thị “Chưa lập”, CTA tạo hóa đơn điều hướng tới route form hóa đơn đang có với roomId và kỳ được chọn. Row có invoice: nhấn vùng thông tin mở `/invoices/:invoiceId`; nút “Ghi nhận thu” mở modal, không để click nút kích hoạt điều hướng hàng.
- PARTIAL là trạng thái trình bày suy ra: status lifecycle UNPAID/OVERDUE và `0 < paidAmount < totalAmount`; hiển thị đã thu và còn nợ. OVERDUE bucket áp dụng status OVERDUE khi chưa có khoản thu một phần; nếu đã thu một phần, row/KPI thuộc PARTIAL để tránh đếm đôi, nhưng label có thể giữ chỉ dấu quá hạn bổ sung.
- Dashboard bucket definitions loại trừ lẫn nhau: PAID khi invoice.status=PAID; PARTIAL khi `paidAmount>0 && remainingAmount>0`; OVERDUE khi invoice.status=OVERDUE và paidAmount=0; UNPAID khi invoice.status=UNPAID và paidAmount=0. NOT_ISSUED là filter bảng, không phải KPI. PENDING_UTILITY/CANCELLED là lifecycle phụ, không gộp vào KPI thu tiền.
- Responsive: desktop dùng bảng; màn hẹp chuyển mỗi row thành card có nhãn trường, giữ nguyên thứ tự đọc. Không yêu cầu cuộn ngang để đọc các trường chính trên viewport 360 CSS px. Thao tác có accessible name; focus giữ trong modal khi mở, đóng đưa focus về nút gọi modal; hỗ trợ keyboard.
- RENTER giữ màn hiện hữu (status filter, debt card không hiện cho renter, grouped invoices, loading/empty/error/pagination và detail link). Không bắt RENTER phải chọn kỳ mới.

## 8. Edge cases and error handling

- Kỳ không có phòng đủ điều kiện: summary toàn 0, progress 0%, empty kỳ; không phải API error.
- Có eligible phòng nhưng filter không khớp: summary theo filter bằng 0 và empty filter; khi filter status đang chọn, NOT_ISSUED vẫn được tính invoicedCount=0 trong tập lọc và tổng eligible là số hàng phù hợp filter.
- Tập kỳ/hostel/search không thuộc owner phải không rò dữ liệu; không cho client truyền ownerId.
- Pending utility invoice có total null: không chia/đưa vào bucket tiền; hiển thị “Chờ điện nước”, không cho ghi thu.
- Payment amount race/đã thanh toán bởi phiên khác: server 400/409 theo error hiện hữu; modal hiển thị lỗi, tải lại row và không gửi lần hai cho request đang xử lý.
- Duplicate transactionReference, mất mạng/timeout, server error: giữ dữ liệu modal, cho thử lại; khi retry cần tránh tự submit lặp từ UI đang pending. Backend đảm bảo unique ref hiện có.
- 401/403: theo cơ chế auth hiện tại; 403 không giả lập empty; 404 detail hiển thị lỗi hóa đơn không tồn tại.
- Dữ liệu lịch sử payment có tổng đã thu lớn hơn total (legacy/corrupt): remaining clamp về 0, không hiển thị âm và không bật thu.
- Chuyển tháng nhanh: response cũ không được ghi đè kỳ mới; áp dụng request sequence/cancellation tương tự component hiện tại.

## 9. Reuse plan

- Mở rộng `rentalhub-fe/src/app/invoices/invoice-list/{invoice-list.ts,invoice-list.html,invoice-list.css}` và model `rentalhub-fe/src/app/models/invoice.model.ts`; giữ nhánh RENTER của component.
- Mở rộng `rentalhub-fe/src/app/services/http-service.ts` cho endpoint tổng hợp và tái sử dụng `invoiceDetail`, `invoicePaymentHistory`, `recordPayment`, `createInvoice` cùng route tạo hóa đơn có sẵn.
- Backend tái sử dụng `InvoiceDetailController` (`/api/invoices`), `InvoiceService`/`InvoiceServiceImpl`, `InvoiceRepository`, `InvoiceMapper`, `InvoiceResponse`, `RecordPaymentRequest`, `UtilityBillPaymentRepository` ledger và các common response/error/auth hiện hữu. Thêm DTO/service method/query cần thiết; không tạo một cơ chế thanh toán khác.
- Quy tắc hợp đồng tham chiếu `InvoiceServiceImpl.resolveContractForPeriod`, `contractCoversPeriod`, `INVOICE_ELIGIBLE_CONTRACT_STATUSES`; quy tắc tiền/thu tham chiếu `recordPayment`.
- Component test ở frontend; service/repository tests theo cách test của `InvoiceServiceImplTest`; controller security/API tests phù hợp test hiện có. Schema không đổi nếu không cần thêm index; nếu cần index thì migration Flyway.

## 10. Non-functional requirements

- Mọi truy vấn owner-scoped phải áp owner từ principal trong điều kiện DB/query trước pagination, không lọc quyền ở frontend.
- Không tải toàn bộ invoice/payment ledger để tính KPI trong Angular; KPI phải cùng snapshot logic phía backend và áp dụng server-side filters.
- Tiền dùng decimal, không dùng float cho tính toán server-side. Với phép hiển thị progress dùng số nguyên phần trăm.
- Tương thích breakpoint/typography/tokens và accessibility conventions hiện có; vùng click, keyboard focus và trạng thái loading/error có tên/announcement phù hợp.
- Không đổi hành vi endpoint đang được RENTER sử dụng.

## 11. Test and verification plan

- Backend service/repository: contract date coverage (đầu/cuối tháng, hợp đồng vừa kết thúc, không có contract, nhiều ACTIVE conflict, chọn contract gần nhất), room chưa có invoice, phòng thuộc owner khác, mỗi bucket và filter kết hợp, KPI độc lập pagination, decimal ledger, total null, trạng thái PENDING_UTILITY/CANCELLED, paging/tie-break order.
- Backend controller/security: validation year/month/page/size/status; OWNER được phép; RENTER/OWNER khác bị chặn hoặc dữ liệu không thuộc quyền không rò; response success envelope + shape; payment endpoints vẫn giữ quyền hiện có.
- Frontend unit/component: các AC-1..AC-9, các cột theo đúng tên/thứ tự, debounce, đổi kỳ và response cũ, modal validation/error/success, responsive card label, keyboard/focus modal, renter regression.
- Chạy `mvn -q verify` trong `rentalhub-be`; chạy test frontend qua script test hiện có trong `rentalhub-fe` và build Angular. Mọi gate phải pass trước code review.

## 12. Open questions and assumptions

- Giả định “partial” là phân loại giao diện từ số tiền trong payment ledger, không phải trạng thái invoice mới; khớp service hiện tại vốn giữ UNPAID/OVERDUE cho tới khi trả đủ.
- Giả định NOT_ISSUED bao gồm phòng đủ điều kiện contract nhưng kỳ chưa có invoice; không đưa phòng trống/không có contract vào eligible set.
- Giả định KPI tính trên tập sau filter hostel/search/status để phản ánh đúng tập đang xem, nhưng không bị cắt bởi pagination; status filter NOT_ISSUED có eligible count là số phòng phù hợp nhưng invoicedCount bằng 0.
- Cần người duyệt xác nhận quy tắc nghiệp vụ có muốn bao gồm phòng trống không có hợp đồng trong “tổng phòng” hay không; spec chọn chỉ phòng có hợp đồng bao phủ tháng vì giá/renter/invoice gắn với contract.
- Cần xác nhận sản phẩm có muốn nhóm invoice OVERDUE đã thu một phần vào KPI OVERDUE thay vì PARTIAL; spec chọn bucket loại trừ nhau, ưu tiên PARTIAL và giữ overdue như chỉ dấu phụ.
