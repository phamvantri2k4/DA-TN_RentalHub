# Code review - FEAT-room-search - attempt 3

Verdict: **CHANGES_REQUESTED**

## Scope reviewed

- Working tree chưa commit; không có commit range. Đã đọc toàn bộ 23 file sửa và 8 file mới của change set:
  - Backend: `PageRequestUtils`, `RoomController`, `RoomMapper`, `RoomRepository`, `RoomService`, `RoomServiceImpl`, `RoomServiceImplTest`, `RoomSearchResponse`, `RoomMapperTest`.
  - Frontend: `app.routes.ts`, `components/dropdown/*`, `components/sidebar/sidebar.ts`, `home/home.html`, `models/room.model.ts`, `models/search.model.ts`, `owner/hostel-detail/*`, `owner/room-detail/*`, `services/http-service.ts`, `utils/display/room-display.ts`, `utils/search/live-search.ts`, `renter/room-search/*`, `styles.css`.
  - Test mới: `hostel-detail.spec.ts`, `room-search.spec.ts`, `RoomMapperTest.java`.
- Phạm vi chức năng: tìm phòng công khai cho renter; tìm/lọc/sắp xếp/phân trang phòng trong trang chi tiết nhà trọ của owner; dropdown trạng thái phòng ở trang chi tiết phòng; các helper dùng chung cho dropdown, debounce và hiển thị trạng thái.
- **Không có `specs/FEAT-room-search/spec.md`**. Các AC dưới đây được suy ra từ yêu cầu người dùng trong phiên làm việc, không phải AC đã được phê duyệt trong spec.
- Review read-only với DB; không commit/push, không thay đổi schema/dữ liệu.

## Checks performed

1. **AC traceability:** lập bảng AC suy luận -> code -> test/runtime proof; đối chiếu cả yêu cầu realtime, nút xoá lọc, dropdown trạng thái và thứ tự chồng lớp.
2. **Read whole files:** đọc toàn bộ các file thay đổi, không chỉ hunk; đối chiếu với `GenericSpecification`, `GenericSortBuilder`, `PageRequestUtils`, `PostServiceImpl` và các component dùng chung.
3. **DRY sweep:** rà từng hàm/type/constant mới; so sánh `searchRooms` với `searchHostelRooms`, `keywordSpecification` với `PageRequestUtils.normalizeKeyword`/`escapeLikePattern`, các danh sách status/sort và các khối pager của hai màn hình.
4. **Clean code:** kiểm tra naming, dead code, magic value, comment, độ phức tạp của handler search/filter/sort/pager và CSS còn sót selector cũ.
5. **Correctness:** kiểm tra reset page khi đổi filter/sort, race request sequence, race debounce với pager, empty/error/loading state, paging, sort tie-breaker và các nhánh invalid range.
6. **Contract:** đối chiếu `RoomSearchQuery`/`HostelRoomSearchQuery` -> payload `{filters, sorts}` -> `SearchRequest`; `RoomSearchResponse` -> `RoomSearchResult`; `PageResponse` -> `PageData`; `Room` -> `RoomResponse`.
7. **Security:** `@PreAuthorize("isAuthenticated()")` cho public search, `hasRole('OWNER')` + kiểm tra ownership cho owner search; không lộ phòng ngoài scope, không có secret hay dữ liệu nhạy cảm trong log.
8. **Test:** đọc toàn bộ test mới; xác định test nào thực sự chạy behaviour, test nào mock mất phần specification, và test nào còn thiếu cho yêu cầu mới.
9. **Conventions:** đối chiếu layering, reuse inventory trong `GEMINI.md`, vị trí CSS/helper và cách đặt tên file/component.
10. **Gates:** chạy `mvn -q verify`, `npx ng test --watch=false`, `npx ng build`, `git diff --check`; kết quả ở phần Gate evidence.

## Findings

### Blocker

- **[blocker]** `rentalhub-fe/src/app/renter/room-search/room-search.ts:136-146,169-170` và `rentalhub-fe/src/app/owner/hostel-detail/hostel-detail.ts:169-179,329-330` - **Pager click trong lúc debounce đang chờ sẽ huỷ mất lần reset page về 0.**
  - Kịch bản: người dùng đang ở trang 2, gõ từ khoá mới (timer 350 ms được schedule, `loading` vẫn `false`), rồi bấm Previous/Next trước khi timer chạy. `nextPage()`/`nextRoomPage()` thấy `!loading` nên cho phép đổi page; sau đó `loadRooms()` gọi `liveSearch.cancel()`/`liveRoomSearch.cancel()` ở dòng 170/330, xoá timer mà lẽ ra sẽ set `page = 0`. Request gửi đi dùng keyword mới nhưng page cũ + 1.
  - Hệ quả: kết quả bị lấy sai trang; nếu keyword mới có ít trang hơn, backend trả page rỗng và UI hiển thị `Trang 2 / 1` hoặc “Không tìm thấy phòng phù hợp” dù thực tế có kết quả ở trang 1. Đây là sai behaviour của yêu cầu realtime + phân trang, không phải chỉ là race hiếm gặp về network.
  - Fix: cho `DebouncedSearch` biết trạng thái pending (ví dụ `isPending()` hoặc `flush()`), rồi trong `previousPage`/`nextPage`/`previousRoomPage`/`nextRoomPage` hoặc flush pending search (cancel timer, `page = 0`, load) hoặc disable pager khi pending. Không chỉ bỏ `cancel()` trong `loadRooms()` vì timer cũ sẽ chạy sau đó và tạo request thứ hai. Thêm regression test cho cả hai component: gõ keyword, gọi pager trước `LIVE_SEARCH_DEBOUNCE_MS`, assert request dùng `page = 0` và keyword mới.

### Major

- **[major]** `rentalhub-be/src/main/java/rentalhub_be/services/impl/RoomServiceImpl.java:214-250` - **Hai method `searchRooms` và `searchHostelRooms` copy nguyên pipeline 9 dòng.**
  - Cả hai cùng `PageRequestUtils.sanitize`, cùng tách `keyword` khỏi `filters`, cùng ghép `GenericSpecification` + `keywordSpecification`, cùng `GenericSortBuilder.applySorts` và `roomRepository.findAll`. Chỉ khác scope specification, cờ `includeHostelFields`, mapper và kiểu response.
  - Đây là duplication thật trong cùng feature; lần sửa tới nếu thêm filter/sort mới sẽ phải sửa hai nơi và dễ lệch hành vi. Fix: tách một private helper, ví dụ `findRoomPage(Specification<Room> scope, boolean includeHostelFields, SearchRequest request, Pageable pageable)` trả `Page<Room>`, rồi mỗi public method chỉ map sang DTO tương ứng.

- **[major]** `rentalhub-be/src/main/java/rentalhub_be/services/impl/RoomServiceImpl.java:274-295` - **Keyword search tự viết lại normalize và bỏ qua `PageRequestUtils.escapeLikePattern`.**
  - Dòng 285 tự `trim().toLowerCase(...)`; dòng 295 tạo `"%" + keyword + "%"` mà không escape `%`/`_`. Trong repo đã có `PageRequestUtils.normalizeKeyword` (`PageRequestUtils.java:24`) và `PageRequestUtils.escapeLikePattern` (`:29`), đang được dùng đúng ở `PostServiceImpl.getMyPosts` (`PostServiceImpl.java:136-142`) với `ESCAPE '!'`.
  - Hệ quả: keyword `%` khớp toàn bộ, keyword `_` khớp ký tự bất kỳ; hành vi khác với search tin đăng hiện có và trái với comment của helper “user keywords are matched literally”. Đây là lỗi reuse + behaviour, không phải injection vì giá trị vẫn là bind parameter.
  - Fix: dùng `PageRequestUtils.normalizeKeyword(...)` rồi `escapeLikePattern(...)`, dùng `builder.like(expression, pattern, '!')` cho tất cả predicate keyword, và thêm test cho `%`/`_`.

### Minor

- **[minor]** `rentalhub-be/src/test/java/rentalhub_be/services/impl/RoomServiceImplTest.java:778-899` - Test service mock `roomRepository.findAll(any(Specification.class), any(Pageable.class))`, nên public scope, keyword, status, province và price/area predicate không được execute. Test hiện chỉ chứng minh paging/sort/mapping. Nên thêm specification test hoặc integration test; runtime API ở attempt 1/2 là bằng chứng tạm thời nhưng không phải regression test.
- **[minor]** `rentalhub-fe/src/app/renter/room-search/room-search.spec.ts:93-96` - Test mới chỉ assert nút “Xoá bộ lọc” tồn tại và không disabled; chưa test click xoá filter và reload trang 1. Owner có test reset (`hostel-detail.spec.ts:222-239`) nhưng public thì chưa. Thêm test click cho public.
- **[minor]** `rentalhub-fe/src/app/owner/hostel-detail/hostel-detail.html:146-160` - Input tìm phòng của owner nằm trong `<label>` nhưng label không có text; SVG là `aria-hidden`, nên accessible name phụ thuộc vào placeholder. Thêm `aria-label` (hoặc label ẩn) cho input, ví dụ “Tìm phòng theo tên hoặc mô tả”.
- **[minor]** `rentalhub-fe/src/app/renter/room-search/room-search.ts:120-130` và `rentalhub-fe/src/app/owner/hostel-detail/hostel-detail.ts:161-167` - Hai nút xoá lọc có semantics khác nhau: public giữ nguyên `sort`, owner reset `sort = 'newest'`. Nên thống nhất (nếu sort không phải filter thì bỏ reset sort ở owner; nếu muốn reset toàn bộ thì public cũng reset sort) và ghi rõ trong handoff.
- **[minor]** `rentalhub-fe/src/styles.css:255-391` - Toolbar/pager của owner vẫn là CSS global với prefix `.rooms-*` để giữ component dưới budget 12 kB. Cách này đã được ghi nhận từ attempt 2; nếu có màn hình thứ ba dùng lại nên tách shared component/stylesheet thay vì tiếp tục mở rộng global stylesheet.
- **[minor]** `rentalhub-fe/src/app/services/http-service.ts:431-487` - Mapping `RoomSearchQuery`/`HostelRoomSearchQuery` -> `{filters, sorts}` chưa có test HTTP client trực tiếp; component test mock `HttpService`. Nên thêm test `HttpTestingController` để khoá payload contract.
- **[minor]** `rentalhub-be/src/main/java/rentalhub_be/services/impl/RoomServiceImpl.java:49,237` - Service dùng `DEFAULT_PAGE_SIZE = 9`, trong khi owner controller mặc định 12. Controller luôn truyền size nên runtime đúng, nhưng nếu service được gọi trực tiếp ở nơi khác sẽ lệch default. Nên tách constant theo endpoint hoặc truyền default rõ ràng.

### Note

- **[note]** Không có `spec.md`: AC được suy ra từ yêu cầu người dùng; nếu có spec chính thức cần đối chiếu lại.
- **[note]** Không có commit range: report dựa trên working tree chưa commit.
- **[note]** `/rooms/search` chỉ nằm dưới `authGuard`, không có renter guard; sidebar chỉ hiện cho RENTER nhưng OWNER/ADMIN vẫn mở được URL. Đây là quyết định có chủ đích vì backend chỉ trả dữ liệu public.
- **[note]** Attempt 3 không chạy lại runtime API với MySQL; các AC về public scope/authorization dựa trên runtime evidence của attempt 1/2, còn gates và test hiện tại đã chạy lại đầy đủ.

## AC traceability

Do không có spec, đây là AC suy ra từ yêu cầu người dùng.

- AC-1: Trang tìm phòng công khai `/rooms/search` và mục sidebar cho RENTER -> `app.routes.ts:53-57`, `sidebar.ts:30-37`, `room-search.ts/html` -> test: `room-search.spec.ts:74-96` -> **PASS**
- AC-2: Public search lọc keyword/tỉnh/giá/diện tích, sort và phân trang -> `room-search.ts:28-34,179-189`, `http-service.ts:431-465`, `RoomServiceImpl.java:214-229` -> test: `room-search.spec.ts:123-147,244-263`, `RoomServiceImplTest.java:778-834` -> **PASS**
- AC-3: Public scope chỉ trả phòng `AVAILABLE` thuộc hostel `ACTIVE` và có post `PUBLISHED` -> `RoomServiceImpl.java:257-272` -> automated test: **NOT COVERED** (gap F-4); runtime/DB proof ở attempt 1/2 -> **PASS (runtime), test gap**
- AC-4: Public search realtime sau debounce, không cần nút tìm; nút xoá lọc luôn hiện/enabled; Enter tìm ngay -> `room-search.ts:52-55,97-130`, `room-search.html:25-94`, `live-search.ts` -> test: `room-search.spec.ts:149-216,93-96` -> **PASS normal path; F-1 race ở pager, F-5 thiếu test click reset**
- AC-5: Owner hostel detail có search/lọc trạng thái/sort/pager; keyword realtime, status/sort immediate, đổi filter reset trang 1 -> `hostel-detail.ts:49-67,120-179,329-370`, `hostel-detail.html:145-286`, `http-service.ts:467-487` -> test: `hostel-detail.spec.ts:101-280` -> **PASS normal path; F-1 race ở pager**
- AC-6: Dropdown lọc trạng thái owner dùng chung `DropdownComponent`, đồng bộ style/behaviour với dropdown sort -> `hostel-detail.html:162-175`, `dropdown.ts/html/css` -> test: `hostel-detail.spec.ts:101-120` render; static review -> **PASS**
- AC-7: Dropdown trạng thái ở room-detail dùng `DropdownComponent`, giữ tone/dot/spinner/disabled/aria; panel không bị card giá/cọc che -> `room-detail.html:92-107`, `room-detail.ts:63-66,247-298`, `room-detail.css:120,257-313`, `dropdown.css:20,98-108` -> test: `room-detail.spec.ts:152-214`; static stacking + synthetic Chrome check trước đó -> **PASS**
- AC-8: Public endpoint yêu cầu đăng nhập; owner endpoint chỉ OWNER sở hữu hostel; không lộ dữ liệu -> `RoomController.java:112-132`, `RoomServiceImpl.java:233-235` -> test: `RoomServiceImplTest.java:882-899`; runtime 401/403/404 ở attempt 2 -> **PASS**
- AC-9: Contract backend/frontend khớp; dùng lại `SearchRequest`/`FilterCriteria`/`GenericSpecification`/`GenericSortBuilder`/`PageRequestUtils` -> `RoomSearchResponse`, `RoomSearchResult`, `SearchRequest`, `SortCriteria`, `PageResponse`/`PageData`, `GenericSpecification`, `GenericSortBuilder` -> test: `RoomMapperTest.java:21-41`, `RoomServiceImplTest.java:778-899` -> **PASS, nhưng còn F-2/F-3**
- AC-10: Không đổi API/schema/dữ liệu, không có migration hay secret -> static review; không có file migration mới -> **PASS**
- AC-11: Test và gate xanh -> `mvn -q verify`, `npx ng test --watch=false`, `npx ng build`, `git diff --check` -> **PASS**
- AC-12: UI có đủ loading/empty/error/success, key ổn định, aria cho các control chính -> template + `room-search.spec.ts`, `hostel-detail.spec.ts`, `room-detail.spec.ts` -> **PASS, còn F-6**

## Deferred minor findings (must appear in the handoff document)

- F-4: Thêm specification/integration test cho public scope, keyword, status, province, price/area.
- F-5: Thêm test click nút “Xoá bộ lọc” ở public search.
- F-6: Bổ sung accessible name cho input tìm phòng của owner.
- F-7: Thống nhất semantics reset sort giữa public và owner.
- F-8: Ghi nhận CSS toolbar/pager đang ở global `styles.css`; tách shared component nếu có caller thứ ba.
- F-9: Thêm HTTP client test cho mapping search payload.
- F-10: Làm rõ default page size 9 của service và 12 của owner controller.

## Gate evidence

- `mvn -q verify` (backend): **PASS**, exit 0. Surefire: **10 report, 165 tests, 0 failures, 0 errors, 0 skipped**. Các dòng `ERROR` của `AccountDeletionSchedulerTest` và `RoomImageStorageServiceImplTest` là log của test scenario, không phải test failure.
- `npx ng test --watch=false` (frontend): **PASS**, exit 0. **6 test files, 54 tests passed**.
- `npx ng build` (frontend): **PASS**, exit 0; không còn warning budget. Initial total 311.06 kB; `styles` 16.31 kB; `hostel-detail` chunk 33.67 kB; `room-detail` chunk 87.31 kB.
- `git diff --check`: **PASS**, exit 0; không có whitespace error.
- Working tree vẫn chưa commit; không có thay đổi schema/dữ liệu.

## Limitations / residual risks

- **Không có spec:** AC được suy ra; nếu có spec chính thức cần đối chiếu lại.
- **Không có commit range:** report dựa trên working tree chưa commit.
- **Runtime API không chạy lại ở attempt 3:** AC-3 và AC-8 dựa trên runtime evidence của attempt 1/2; các gate và test hiện tại đã chạy lại.
- **Pager/debounce race chưa có test:** F-1 là lý do chính của verdict `CHANGES_REQUESTED`; cần fix và thêm regression test trước khi review lại.
- **Backend specification chưa được test tự động:** F-4 vẫn là residual risk cho regression.
