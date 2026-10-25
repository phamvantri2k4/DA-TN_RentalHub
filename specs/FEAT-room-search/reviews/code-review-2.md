# Code review - FEAT-room-search - attempt 2

Verdict: **APPROVE**

## Scope reviewed

- Working tree chưa commit; không có commit range. Review bổ sung cho attempt 1, tập trung vào phạm vi mới:
  - Backend: `RoomController`, `RoomService`, `RoomServiceImpl`, `RoomServiceImplTest`.
  - Frontend: `owner/hostel-detail/*`, `services/http-service.ts`, `models/room.model.ts`, `models/search.model.ts`, `utils/display/room-display.ts`, `renter/room-search/room-search.ts`, `owner/room-detail/room-detail.ts`, `styles.css`.
  - Test mới: `owner/hostel-detail/hostel-detail.spec.ts`.
- Tính năng mới: tìm kiếm/lọc/sắp xếp/phân trang danh sách phòng **ngay trong trang chi tiết nhà trọ của OWNER**, bên cạnh trang tìm phòng công khai `/rooms/search` đã review ở attempt 1.
- **Không có `specs/FEAT-room-search/spec.md`**. Các AC dưới đây được suy ra từ yêu cầu người dùng trong phiên làm việc, không phải AC đã được phê duyệt trong spec.
- Review read-only với DB; không commit/push, không thay đổi schema/dữ liệu.

## Checks performed

1. **AC traceability:** lập bảng AC suy luận -> code -> test/runtime proof cho phạm vi owner.
2. **Read whole files:** đọc toàn bộ `RoomServiceImpl`, `RoomController`, `hostel-detail.ts/html`, `http-service.ts`, `room-display.ts`, `room-search.ts`, `room-detail.ts` và test mới.
3. **DRY sweep:** rà các type/hàm/constant mới; phát hiện trùng danh sách sort/status giữa trang tìm phòng và trang chi tiết hostel, đã tách về `room-display.ts`.
4. **Clean code:** kiểm tra naming, dead code, magic value, comment, độ phức tạp của các handler search/filter/sort/pager.
5. **Correctness:** kiểm tra reset page khi đổi filter/sort, giữ filter khi đổi trang, tổng số phòng, empty state có/không có filter, error state, race request sequence, default page size 12.
6. **Contract:** đối chiếu `HostelRoomSearchQuery` -> payload `{filters, sorts}` -> `SearchRequest`; `RoomResponse` -> `Room`; `PageResponse` -> `PageData`.
7. **Security:** `@PreAuthorize("hasRole('OWNER')")`, kiểm tra ownership trước khi query, không lộ phòng của owner khác; runtime thử token RENTER và không token.
8. **Test:** đọc test service và 10 test component mới; xác nhận test assert behaviour, không mock-away logic của component.
9. **Conventions:** đối chiếu layering, reuse `GenericSpecification`/`GenericSortBuilder`/`PageRequestUtils`, không thêm filter engine.
10. **Gates:** `mvn -q verify`, `npx ng test --watch=false`, `npx ng build`, `git diff --check`; kết quả ở phần Gate evidence.

## Findings

Không phát hiện **blocker** hoặc **major** còn mở.

### Resolved during this round

- **[major, fixed]** `rentalhub-fe/src/app/owner/hostel-detail/hostel-detail.ts` và `hostel-detail.html` - hành vi search/filter/sort/pager của owner chưa có test component, trong khi đây là UI mới có nhiều nhánh trạng thái. **Fix:** thêm `hostel-detail.spec.ts` với 10 test: load trang đầu, keyword, status, sort, reset, pager, empty state có/không filter, error state.
- **[major, fixed]** `rentalhub-fe/src/app/renter/room-search/room-search.ts` và `owner/hostel-detail/hostel-detail.ts` (trước khi sửa) - danh sách sort/status bị lặp giữa hai màn hình. **Fix:** tách `ROOM_STATUS_OPTIONS`, `ROOM_STATUS_FILTER_OPTIONS`, `ROOM_SEARCH_SORT_OPTIONS` về `utils/display/room-display.ts:6-23`; `room-search`, `hostel-detail` và `room-detail` cùng dùng chung.
- **[minor, fixed]** `rentalhub-fe/src/app/owner/hostel-detail/hostel-detail.css` - component style vượt budget 12 kB (13.65 kB, warning 1.65 kB). **Fix:** chuyển CSS toolbar/pager mới sang `styles.css` với prefix `.rooms-*` duy nhất; build không còn warning.

### Minor (deferred)

- **[minor]** `rentalhub-be/src/test/java/rentalhub_be/services/impl/RoomServiceImplTest.java:837-899` - test owner search mock `roomRepository.findAll`, nên predicate `status`/`keyword` và scope hostel không được execute trong unit test. Đã bù bằng runtime API thật; nên thêm specification test/integration test nếu muốn khóa hồi quy lâu dài.
- **[minor]** `rentalhub-fe/src/app/services/http-service.ts:467-487` - mapping `HostelRoomSearchQuery` -> `{filters, sorts}` chưa có unit test HTTP client trực tiếp; component test mock `HttpService`, runtime đã xác minh payload thật.
- **[minor]** `rentalhub-fe/src/styles.css:255-391` - toolbar/pager của hostel detail đang là CSS global với prefix riêng. Cách này giữ component dưới budget nhưng làm tăng stylesheet toàn cục; nếu có thêm màn hình dùng chung nên tách component/stylesheet pager.
- **[minor]** `rentalhub-be/src/main/java/rentalhub_be/services/impl/RoomServiceImpl.java:49,237` - service dùng default page size 9, trong khi controller owner dùng 12. Controller luôn truyền size nên runtime đúng; nên đặt constant riêng nếu service được gọi trực tiếp ở nơi khác.
- **[minor]** `rentalhub-be/src/main/java/rentalhub_be/common/specification/GenericSpecification.java:75` - filter `status` gửi string từ JSON được Hibernate coercion sang enum; runtime đã chứng minh đúng nhưng chưa có test riêng cho contract này.
- **[minor]** `rentalhub-fe/src/app/owner/hostel-detail/hostel-detail.ts:114-116` - `hasRoomFilters` không tính `roomSort`, nên nút "Xoá lọc" không hiện khi chỉ đổi sort. Đây là lựa chọn UX, không phải lỗi.
- **[minor]** `rentalhub-be/src/main/java/rentalhub_be/services/impl/RoomServiceImpl.java:274-308` - keyword `%`/`_` chưa escape, giống user search hiện có. Không phải injection (bind parameter) nhưng `%` khớp toàn bộ; có thể dùng `PageRequestUtils.escapeLikePattern` sau này.
- **[minor]** `rentalhub-be/src/main/java/rentalhub_be/services/impl/RoomServiceImpl.java:274` - owner keyword chỉ tìm tên/mô tả phòng; public search tìm thêm tên/địa chỉ/phường/tỉnh của hostel. Đây là chủ đích để tránh kết quả trùng lặp trong một hostel, đã ghi rõ trong code.

## AC traceability

Do không có spec, đây là AC suy ra từ yêu cầu người dùng.

| AC | Code | Proof | Result |
|---|---|---|---|
| AC-O1: Trang chi tiết hostel của OWNER có ô tìm kiếm, lọc trạng thái, sắp xếp và phân trang ngay trên danh sách phòng | `hostel-detail.html:145-189,273-287`; `hostel-detail.ts:57-58,130-168` | Component test `hostel-detail.spec.ts:100-206`; `npx ng build` pass | PASS |
| AC-O2: Tìm theo tên/mô tả phòng; lọc theo trạng thái; sort mới nhất/giá/diện tích; đổi filter reset về trang 1 | `RoomServiceImpl.java:233-251,274-308`; `http-service.ts:467-487`; `hostel-detail.ts:130-168,318-368` | Backend test `RoomServiceImplTest.java:837-899`; component test keyword/status/sort/reset; runtime keyword `Phòng 105` -> 1, status `AVAILABLE` -> 5, sort price/area đúng | PASS |
| AC-O3: Chỉ OWNER sở hữu hostel mới xem được danh sách; hostel không tồn tại trả 404; owner khác bị 403 | `RoomController.java:121-132`; `RoomServiceImpl.java:233-251`; `getOwnedHostel` | Runtime: không token -> 401, RENTER -> 403 `AUTH_FORBIDDEN`, hostel 999999 -> 404 `HOSTEL_NOT_FOUND`; unit test `searchHostelRooms_rejectsOtherOwner` | PASS |
| AC-O4: Phân trang mặc định 12 phòng/trang, hiển thị tổng số phòng và pager | `RoomController.java:127`; `hostel-detail.ts:55,120-168`; `hostel-detail.html:141,273-287` | Runtime default size = 12; component test pager trang 1/2 và 2/2 | PASS |
| AC-O5: Dùng lại `GenericSpecification`, `GenericSortBuilder`, `PageRequestUtils`, `SearchRequest`, `FilterCriteria`; không viết filter engine mới | `RoomServiceImpl.java:243-246`; `RoomController.java:121-132`; `http-service.ts:467-487` | Static review; không có class filter mới; backend test verify `findAll(Specification, Pageable)` và sort | PASS |
| AC-O6: Không làm hỏng trang tìm phòng công khai `/rooms/search` | `RoomServiceImpl.java:214-230`; `room-search.ts`; `room-search.spec.ts` | Runtime public search -> HTTP 200, total 1, id 7; frontend 47 test pass; build pass | PASS |
| AC-O7: Có test và gate xanh | `RoomServiceImplTest`, `hostel-detail.spec.ts`, `room-search.spec.ts` | `mvn -q verify` 165 test; `npx ng test` 47 test; `npx ng build` pass; `git diff --check` pass | PASS |

## Gate evidence

- `mvn -q verify` (backend): **PASS**, exit 0. Surefire: 10 report, **165 tests, 0 failures, 0 errors, 0 skipped**. Các dòng `ERROR` của `AccountDeletionSchedulerTest`/`RoomImageStorageServiceImplTest` là log của test scenario, không phải test failure.
- `npx ng test --watch=false` (frontend): **PASS**, exit 0. **6 test files, 47 tests passed** (thêm 10 test cho owner hostel detail).
- `npx ng build` (frontend): **PASS**, exit 0; không còn warning budget. `styles` 16.38 kB, `hostel-detail` chunk 33.59 kB.
- `git diff --check`: **PASS**, exit 0; không có whitespace error.
- Runtime API (backend đang chạy ở `localhost:8080`, MySQL thật, đăng nhập admin từ `.env`, không in secret):
  - Public regression: `POST /api/rooms/search` -> HTTP 200, `totalElements=1`, id `7`.
  - Owner search không token: HTTP 401.
  - Active owner: 1; hostels `25(5), 23(0), 8(0), 7(0)`.
  - Owner hostel 25, không filter: HTTP 200, `totalElements=5`, page 0, size 50, pages 1.
  - Default size: HTTP 200, `size=12`, page 0.
  - Status `AVAILABLE`: HTTP 200, total 5, tất cả room đều `AVAILABLE`.
  - Keyword `Phòng 105`: HTTP 200, total 1, tất cả kết quả khớp tên/mô tả.
  - Price ASC: HTTP 200, ids `3,2,1,4,7`; các phòng cùng giá 2.000.000 được xếp id `3,2,1` (id DESC). Price DESC: ids `7,4,3,2,1`.
  - Area ASC: HTTP 200, ids `1,7,3,2,4` (25, 36, 36, 36, 63; tie-breaker id DESC).
  - Paging `size=1`: page 0/1 trả HTTP 200, `page=0/1`, id khác nhau.
  - Hostel không tồn tại: HTTP 404, `HOSTEL_NOT_FOUND`.
  - Token RENTER: HTTP 403, `AUTH_FORBIDDEN`.
- DB read-only (từ attempt 1, dữ liệu không đổi): Flyway schema version `11`; 5 phòng `AVAILABLE`, 1 post `PUBLISHED`, 4 hostel `ACTIVE`; public scope trả 1 phòng id `7`. Không có migration/schema change nào được tạo.

## Limitations / residual risks

- **Không có spec:** AC được suy ra từ yêu cầu người dùng; nếu có spec chính thức cần đối chiếu lại.
- **Không có commit range:** report dựa trên working tree chưa commit.
- **Chỉ có 1 active owner trong DB runtime**, nên nhánh owner khác bị 403 được chứng minh bằng unit test, không phải runtime.
- **Owner search unit test mock repository**, nên specification status/keyword/scope chưa được execute trong unit test; đã bù bằng runtime API thật.
- **Frontend HTTP mapping chưa có test HTTP client trực tiếp**; component test mock `HttpService`, runtime đã xác minh payload thật.
- **CSS toolbar/pager đang ở global `styles.css`** để giữ component dưới budget; nếu cần đóng gói tốt hơn nên tách shared component ở feature khác.
- **Keyword wildcard `%`/`_` chưa escape**, giống user search hiện có.
- **`/rooms/search` vẫn không có renter guard**: mọi user đã đăng nhập đều mở được URL; sidebar chỉ hiện cho RENTER. Đây là quyết định có chủ đích, backend chỉ trả dữ liệu public.
