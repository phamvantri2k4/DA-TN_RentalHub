# Code review - FEAT-room-search - attempt 1

Verdict: **APPROVE**

## Scope reviewed

- Working tree chưa commit; không có commit range. Đã review 13 file sửa và 6 file mới:
  - Backend: `PageRequestUtils`, `RoomController`, `RoomMapper`, `RoomRepository`, `RoomService`, `RoomServiceImpl`, `RoomSearchResponse`, `RoomServiceImplTest`, `RoomMapperTest`.
  - Frontend: `app.routes.ts`, `sidebar.ts`, `home.html`, `room.model.ts`, `search.model.ts`, `http-service.ts`, `renter/room-search/*`.
- Feature: tìm phòng cho renter, gồm lọc theo từ khoá/tỉnh-thành/giá/diện tích, sắp xếp, phân trang; backend dùng lại `SearchRequest`/`FilterCriteria`/`GenericSpecification`/`GenericSortBuilder`/`PageRequestUtils`.
- **Không có `specs/FEAT-room-search/spec.md`** và không có commit range. Các AC bên dưới được suy ra từ yêu cầu người dùng trong phiên làm việc, không phải AC đã được phê duyệt trong spec.
- Review read-only với DB; không commit/push, không thay đổi schema/dữ liệu.

## Checks performed

1. **AC traceability:** lập bảng AC suy luận -> code -> test/runtime proof.
2. **Read whole files:** đọc toàn bộ file mới và file sửa, đối chiếu `UserServiceImpl.searchUsers`, `GenericSpecification`, `GenericSortBuilder`, `PageRequestUtils`, `RoomMapper`, `RoomRepository`.
3. **Reuse check:** xác nhận không viết lại filter engine; `RoomServiceImpl.searchRooms` chỉ ghép specification công khai + `GenericSpecification` + keyword specification và dùng `GenericSortBuilder`.
4. **Correctness:** kiểm tra public scope, keyword OR, khoảng giá/diện tích, sort tie-breaker, phân trang, clamp page-size, race khi đổi sort/trang, validation khoảng min/max.
5. **Contract:** đối chiếu `RoomSearchResponse` với `RoomSearchResult`, `PageResponse` với `PageData`, `SearchRequest`/`SortCriteria` với payload frontend.
6. **Security:** `@PreAuthorize("isAuthenticated()")`; không lộ dữ liệu ngoài public scope; JPA dùng bind parameter; Angular interpolation escape nội dung.
7. **DB read-only:** kiểm tra Flyway, cột/index/CHECK constraint của `Rooms`/`Posts`/`Hostels`; đếm dữ liệu public scope.
8. **Runtime:** chạy backend jar trên port `18080`, đăng nhập bằng tài khoản admin trong `.env` (không in secret), gọi API thật với MySQL.
9. **Tests:** đọc test service/mapper/component; xác định phần specification và mapping HTTP chưa được test trực tiếp.
10. **Gates:** `mvn -q verify`, `npx ng test --watch=false`, `npx ng build`, `git diff --check`; kết quả ở phần Gate evidence.

## Findings

Không phát hiện **blocker**.

### Resolved during review

- **[major, fixed]** `rentalhub-fe/src/app/renter/room-search/room-search.ts:96-131` - `onSortChange`, `previousPage`, `nextPage` gọi `loadRooms()` mà không kiểm tra khoảng giá/diện tích. Người dùng có thể nhập min > max, đổi sort hoặc bấm phân trang để bỏ qua validation và nhận kết quả rỗng thay vì thông báo lỗi. **Fix:** thêm `validateFilters()` dùng chung; `loadRooms()` và các thao tác đổi sort/trang đều dừng trước khi gửi request nếu khoảng không hợp lệ. Đã thêm test `does not reload when the area range is invalid and the sort changes`.
- **[minor, fixed]** `rentalhub-fe/src/app/renter/room-search/room-search.html:147` - card hardcode `Còn trống` thay vì dùng helper trạng thái. **Fix:** dùng `statusLabel(room.status)` từ `room-display.ts`.
- **[minor, fixed]** `rentalhub-fe/src/app/home/home.html:92` - ghi chú trang chủ nói mọi role có thể “quản lý tin đăng”. **Fix:** đổi thành câu trung tính “dùng menu bên trái để mở các chức năng của bạn”.
- **[minor, fixed]** `rentalhub-be/src/main/java/rentalhub_be/common/util/PageRequestUtils.java:7` - comment chỉ nói owner/admin trong khi helper đã được renter search dùng. **Fix:** đổi thành “paged list endpoints”.

### Minor (deferred)

- **[minor]** `rentalhub-fe/src/app/renter/room-search/room-search.html:105-189`, `room-search.css` - markup pager/state-card và CSS trùng nhiều với `owner/shared/owner-collection-shell` + `owner/hostel-list.css`. Chưa tách component/stylesheet dùng chung vì phạm vi feature là search page và việc refactor shell owner có rủi ro hồi quy ngoài scope. Ghi vào handoff.
- **[minor]** `rentalhub-be/src/test/java/rentalhub_be/services/impl/RoomServiceImplTest.java:778-834` - test service mock `roomRepository.findAll`, nên bản thân public-scope specification và keyword specification không được execute trong unit test. Đã bù bằng runtime API + SQL log; nếu muốn khóa hồi quy lâu dài nên thêm test specification riêng hoặc integration test.
- **[minor]** `rentalhub-fe/src/app/services/http-service.ts:431-485` - mapping `RoomSearchQuery` -> `{filters, sorts}` chưa có unit test trực tiếp; component test mock `HttpService`, còn runtime đã xác minh payload thật. Nên thêm test HTTP client nếu muốn khóa contract tự động.
- **[minor]** `rentalhub-fe/src/app/app.routes.ts:53-57` - route `/rooms/search` chỉ nằm dưới `authGuard`, không có renter guard; sidebar chỉ hiện cho `RENTER` nhưng OWNER/ADMIN vẫn mở được bằng URL. Đây là quyết định có chủ đích (endpoint chỉ yêu cầu đăng nhập); ghi rõ trong handoff.
- **[minor]** `rentalhub-be/src/main/java/rentalhub_be/services/impl/RoomServiceImpl.java:269` - keyword được đưa vào `LIKE` mà không escape `%`/`_`, giống hành vi user search hiện có. Không phải injection (bind parameter) nhưng `%` sẽ khớp toàn bộ. Có thể dùng `PageRequestUtils.escapeLikePattern` ở lần cải tiến sau.
- **[minor]** `GenericSpecification` chỉ resolve được một cấp dotted path (`hostel.province`). Các filter hiện tại đều nằm trong giới hạn này; nếu sau này cần `hostel.owner.x` phải mở rộng helper.

## AC traceability

Do không có spec, đây là AC suy ra từ yêu cầu người dùng.

| AC | Code | Proof | Result |
|---|---|---|---|
| AC-1: Có màn hình tìm phòng cho renter tại `/rooms/search`, sidebar hiện mục **Tìm phòng** cho `RENTER` | `app.routes.ts:53-57`; `sidebar.ts:30-37`; `renter/room-search/*` | Static review; `npx ng build` pass; component test render trang | PASS |
| AC-2: Lọc theo từ khoá (tên phòng, mô tả, tên/địa chỉ nhà trọ, phường, tỉnh) | `RoomServiceImpl.java:248-281`; `http-service.ts:435-438`; `room-search.html:27-36` | Runtime keyword `105` -> 1, keyword miss -> 0; province keyword -> 1 | PASS |
| AC-3: Lọc theo tỉnh/thành, khoảng giá, khoảng diện tích | `RoomServiceImpl.java:217-224`; `http-service.ts:440-455`; `room-search.html:38-67` | Runtime province exact/ASCII -> 1; price `0..200000000` -> 1, `<=1000000` -> 0; area `30..40` -> 1, `>=40` -> 0 | PASS |
| AC-4: Sắp xếp mới nhất, giá tăng/giảm, diện tích tăng/giảm, có tie-breaker `id DESC` | `GenericSortBuilder`; `http-service.ts:457-474`; `room-search.ts:39-45,96-104` | Unit test verify sort; SQL log `CreatedAt desc, Id desc`, `Price asc, Id desc`, `Area desc, Id desc` | PASS |
| AC-5: Phân trang, mặc định 9 phòng/trang, clamp tối đa 50 | `RoomController.java:112-119`; `PageRequestUtils.java:17-22`; `room-search.ts:13,151-173` | Runtime `size=100` -> response `size=50`; unit test `searchRooms_clampsPageSizeToMaximum`; component test next page | PASS |
| AC-6: Chỉ trả phòng `AVAILABLE` thuộc hostel `ACTIVE` và có post `PUBLISHED` | `RoomServiceImpl.java:231-246` | DB count public scope = 1 (room id 7); runtime chỉ trả room 7; SQL có `Status=?`, `Hostel.Status=?`, `exists ... Posts.Status=?` | PASS |
| AC-7: Backend dùng lại hạ tầng filter/sort chung, không viết filter engine mới | `RoomServiceImpl.java:217-226`; `RoomRepository.java:12`; `GenericSpecification`; `GenericSortBuilder` | Static review; không có class filter mới; unit test verify `findAll(Specification, Pageable)` | PASS |
| AC-8: API contract backend/frontend khớp nhau | `RoomSearchResponse`; `RoomSearchResult`; `PageResponse`; `PageData`; `http-service.ts:476-484` | Runtime response parse đúng field; `npx ng build` pass | PASS |
| AC-9: Endpoint yêu cầu đăng nhập | `RoomController.java:113` | Runtime không token -> `401` | PASS |
| AC-10: Có test và build xanh | `RoomServiceImplTest`, `RoomMapperTest`, `room-search.spec.ts` | `mvn -q verify` 162 tests; `npx ng test` 37 tests; `npx ng build` pass | PASS |

## Gate evidence

- `mvn -q verify` (backend): **PASS**, exit 0. Surefire: 10 report, **162 tests, 0 failures, 0 errors, 0 skipped**. Các dòng `ERROR` của `AccountDeletionSchedulerTest` là log của test scenario, không phải test failure.
- `npx ng test --watch=false` (frontend): **PASS**, exit 0. **5 test files, 37 tests passed**.
- `npx ng build` (frontend): **PASS**, exit 0; output `rentalhub-fe/dist/rentalhub-fe`.
- `git diff --check`: **PASS**, exit 0; không có whitespace error.
- Runtime API (backend jar, port `18080`, MySQL thật):
  - `POST /api/rooms/search` không filter: `totalElements=1`, room id `7`, `status=AVAILABLE`, `price=123456789.00`, `area=36.00`, `province=Tỉnh Gia Lai`.
  - Province exact và ASCII `Gia Lai`: đều `1`.
  - Price `0..200000000`: `1`; `price <= 1000000`: `0`.
  - Area `30..40`: `1`; `area >= 40`: `0`.
  - Keyword `105`: `1`; keyword không tồn tại: `0`.
  - `size=100`: response `size=50`.
  - Không token: `401`.
  - SQL log xác nhận `order by ... CreatedAt desc, Id desc`, `Price asc, Id desc`, `Area desc, Id desc`.
- DB read-only:
  - Flyway validate 11 migration, schema version `11`, `Schema is up to date`; migration mới nhất `V11 AddRoomImages` success.
  - `Rooms`/`Posts`/`Hostels` có các cột/index/CHECK constraint cần thiết; `Rooms.Status` check `AVAILABLE/RENTED/UNAVAILABLE`; `Posts.Status` check gồm `PUBLISHED`.
  - Dữ liệu: 5 phòng `AVAILABLE`, 1 post `PUBLISHED`, 4 hostel `ACTIVE`; query public scope trả đúng 1 phòng (id `7`).
- Không có migration/schema change nào được tạo.

## Limitations / residual risks

- **Không có spec:** AC được suy ra từ yêu cầu người dùng; nếu có spec chính thức cần đối chiếu lại.
- **Không có commit range:** report dựa trên working tree chưa commit.
- **Dữ liệu runtime chỉ có 1 phòng trong public scope**, nên không quan sát được thứ tự nhiều dòng trên API thật; sort được chứng minh bằng SQL order-by + unit test.
- **Frontend HTTP mapping và backend specifications chưa có test trực tiếp**; đã bù bằng runtime API và SQL log, nhưng nên bổ sung test khi có thời gian.
- **Route không renter-guard**: mọi user đã đăng nhập đều mở được `/rooms/search`; sidebar chỉ hiện cho RENTER. Đây là quyết định có chủ đích, không phải thiếu sót bảo mật vì backend chỉ trả dữ liệu public.
- **Keyword wildcard `%`/`_` chưa escape**, giống user search hiện có.
- **UI shell/pager/state CSS còn trùng** với owner collection shell; chưa refactor ngoài scope.
