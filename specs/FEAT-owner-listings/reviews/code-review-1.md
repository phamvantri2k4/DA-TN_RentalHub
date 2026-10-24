# Code review - FEAT-owner-listings - attempt 1

Verdict: **CHANGES_REQUESTED**

## Scope reviewed

- Working tree chưa commit; không có commit range. Đã review 16 file sửa và 7 file mới:
  - Backend: `ErrorCode`, `PostController`, `PostMapper`, `PostRepository`, `PostService`, `PostServiceImpl`, `PostDetailResponse`, `PostServiceImplTest`.
  - Frontend: `app.routes.ts`, `sidebar.ts`, `listing.model.ts`, `listing-display.ts`, `create-listing.html`, `create-listing.ts`, `room-detail.html`, `room-detail.ts`, `http-service.ts`, `owner/listing-list/*`, `owner/listing-detail/*`.
- Feature: màn hình chủ trọ xem danh sách tin đăng, tìm kiếm/phân trang, mở chi tiết tin đăng, và điều hướng từ phòng sang tin đăng đang hoạt động.
- **Không có `specs/FEAT-owner-listings/spec.md`** và không có commit range. Các AC bên dưới được suy ra từ yêu cầu người dùng trong phiên làm việc, không phải AC đã được phê duyệt trong spec.
- Review read-only: không sửa code, không commit/push, không thay đổi DB.

## Checks performed

1. **AC traceability:** lập bảng AC suy luận -> code -> test/verification bên dưới.
2. **Read whole files:** đọc toàn bộ các file mới và các file sửa, không chỉ hunk; đối chiếu với `hostel-list`, `hostel.model.ts`, `HostelServiceImpl`, `RoomServiceImpl`, `RoomImageServiceImpl`.
3. **DRY sweep:** phát hiện lặp logic trang danh sách, query model/service, chuẩn hóa pageable ở backend, CSS status pill; đã ghi finding.
4. **Clean code:** kiểm tra tên hàm/biến, helper một mục đích, dead code, magic value, comment; ghi các điểm nhỏ.
5. **Correctness:** kiểm tra phân trang, sort, tìm kiếm, null/empty, race khi đổi route/search, quyền sở hữu, fallback khi API lỗi.
6. **Contract:** đối chiếu `PostDetailResponse`/`PostResponse`/`PageResponse` với model TypeScript và `ApiSuccess`/`PageData`.
7. **Security:** kiểm tra `@PreAuthorize("hasRole('OWNER')")`, kiểm tra owner qua `RoomService.getOwnedRoom`, escaping template Angular, tham số JPA.
8. **Tests:** đọc test service hiện có; kiểm tra phần mapper bị mock, các nhánh page-size/sort chưa được test; frontend chưa có spec test.
9. **Conventions:** đối chiếu layering, response envelope, error code, route order, quy ước append code cuối file/class.
10. **Gates:** tự chạy `mvn -q verify`, `npx ng build`, `git diff --check`; kết quả ở phần Gate evidence.

## Findings

Không phát hiện **blocker**.

### Major

- **[major]** `rentalhub-fe/src/app/owner/listing-list/listing-list.ts:22-157`, `rentalhub-fe/src/app/owner/hostel-list/hostel-list.ts:22-155`, `rentalhub-fe/src/app/owner/listing-list/listing-list.html:3-87,90-232`, `rentalhub-fe/src/app/owner/hostel-list/hostel-list.html:3-94,96-201` - Trang danh sách tin đăng gần như sao chép nguyên khối trang danh sách nhà trọ: state `keyword/listings/page/loading/error`, `keywordInput` + `debounceTime(320)` + `distinctUntilChanged`, `requestSeq`, các getter phân trang, `loadListings`, cùng bộ khung hero/board/search/skeleton/empty/error/pager. Đây là logic và markup của cùng một màn hình "bộ sưu tập của owner", không phải hai màn hình khác nhau; mỗi lần sửa hành vi phân trang/tìm kiếm sẽ phải sửa hai nơi. **Fix:** tách phần search + phân trang + request state thành base class/helper dùng chung, và tách page shell (hero, board head, search, pager, state) thành component trình bày dùng chung; trang tin đăng chỉ giữ card/item đặc thù.

- **[major]** `rentalhub-fe/src/app/models/listing.model.ts:52-56`, `rentalhub-fe/src/app/models/hostel.model.ts:52-56`, `rentalhub-fe/src/app/services/http-service.ts:400-413`, `rentalhub-fe/src/app/services/http-service.ts:228-239` - `ListingListQuery` trùng hoàn toàn shape với `HostelListQuery` (`page`, `size`, `keyword?`), và `postList()` lặp nguyên đoạn dựng `HttpParams` của `hostelList()`. Đây là duplication thật, không phải hai contract khác nhau. **Fix:** dùng một query model chung (ví dụ `PageListQuery`) và một helper private trong `HttpService` để dựng params cho mọi endpoint list; hai method public chỉ truyền path và kiểu response.

- **[major]** `rentalhub-be/src/main/java/rentalhub_be/services/impl/PostServiceImpl.java:120-129`, `rentalhub-be/src/main/java/rentalhub_be/services/impl/HostelServiceImpl.java:129-138`, `rentalhub-be/src/main/java/rentalhub_be/services/impl/UserServiceImpl.java:248-252` - Đoạn chuẩn hóa `page >= 0`, clamp `size` vào `[1, MAX_PAGE_SIZE]`, fallback `DEFAULT_PAGE_SIZE`, tạo `PageRequest` với sort cố định và trim keyword bị lặp ở ít nhất ba service. `PostServiceImpl` thêm bản sao thứ ba thay vì dùng helper chung. **Fix:** tách helper dùng chung trong `common/` (ví dụ `PageRequestUtils.sanitize(pageable, defaultSize, maxSize, sort)` + `normalizeKeyword`) và cho cả ba service dùng lại; đặt hằng số `MAX_PAGE_SIZE`/sort ở một chỗ.

- **[major]** `rentalhub-fe/src/app/owner/listing-list/listing-list.css:155-200`, `rentalhub-fe/src/app/owner/listing-detail/listing-detail.css:205-249`, `rentalhub-fe/src/app/owner/create-listing/create-listing.css:777-787` - Khối CSS status pill (`.listing-status`, dot, published/pending/rented/rejected/muted/draft) bị lặp gần nguyên văn ở ba stylesheet, chỉ khác padding/font-size nhỏ. Trạng thái tin đăng là một khái niệm dùng chung; hiện tại sửa màu/trạng thái ở một trang sẽ làm ba trang lệch nhau. **Fix:** đưa base + variant vào một stylesheet dùng chung (global hoặc file được import bởi cả ba component), chỉ giữ override kích thước theo ngữ cảnh.

- **[major]** `rentalhub-be/src/main/java/rentalhub_be/mapper/PostMapper.java:30-52`, `rentalhub-be/src/test/java/rentalhub_be/services/impl/PostServiceImplTest.java:220-235` - Mapping mới `toDetailResponse` (hostel name/address/ward/province, room price/deposit/area/status, post title/description/status, images, timestamps) không có test trực tiếp. Test service hiện mock `PostMapper` và chỉ `assertSame(expected, result)`, nên nếu mapper hoán vị hoặc bỏ sót field thì test vẫn xanh; payload thực tế của AC chi tiết tin đăng không được chứng minh. **Fix:** thêm `PostMapperTest` khẳng định toàn bộ field của `PostDetailResponse`, hoặc dùng mapper thật trong test service thay vì mock.

- **[major]** `rentalhub-fe/src/app/owner/room-detail/room-detail.ts:404-422` - `loadActiveListing()` coi mọi lỗi là "phòng không có tin đăng đang hoạt động" và đặt `activeListing = null`. Với lỗi network/500/401 thật, UI sẽ hiện nút **Đăng tin** dù phòng có thể đang có tin active; người dùng bấm vào sẽ bị backend trả `POST_ALREADY_EXISTS` (409). Trạng thái "không có tin" và "không tải được tin" bị gộp làm một. **Fix:** chỉ fallback `null` khi response thành công nhưng không có `data`; với lỗi transport/server, giữ trạng thái trung tính (ẩn/disable CTA, hiện retry hoặc toast) thay vì mời tạo tin mới.

### Minor

- **[minor]** `rentalhub-fe/src/app/owner/create-listing/create-listing.html:121-126`, `rentalhub-fe/src/app/owner/create-listing/create-listing.html:517` - Nút back "Về nhà trọ" và "Huỷ" vẫn trỏ `/owner/hostels`, trong khi entry point mới của luồng đăng tin là `/owner/listings`. Người dùng đi từ danh sách tin đăng sẽ bị đưa sang màn hình khác. **Fix:** đổi hai link này sang `/owner/listings`; giữ các link "Tạo nhà trọ" trỏ `/owner/hostels/create`.

- **[minor]** `rentalhub-fe/src/app/owner/listing-detail/listing-detail.ts:101-110`, `rentalhub-fe/src/app/owner/listing-detail/listing-detail.html:30` - Khi không tải được tin đăng (404/403/lỗi), `backLink` fallback về `/owner/hostels`, không về danh sách tin đăng `/owner/listings`. **Fix:** fallback về `/owner/listings` với label "Về danh sách tin đăng"; chỉ link về phòng khi đã có `listing`.

- **[minor]** `rentalhub-fe/src/app/owner/listing-detail/listing-detail.html:95-102` - Hai action "Xem phòng" và "Quản lý ảnh" cùng trỏ `backLink` (trang chi tiết phòng). Nhãn "Quản lý ảnh" hứa một đích đến khác và làm hai nút redundant. **Fix:** trỏ "Quản lý ảnh" tới route/anchor quản lý ảnh thật, hoặc đổi nhãn/bỏ nút nếu chỉ muốn về phòng.

- **[minor]** `rentalhub-fe/src/app/owner/listing-detail/listing-detail.html:254` - Footer dùng `createdAtText(l.updatedAt)` cho mốc "Cập nhật", trong khi đã có `updatedAtText()` tại `listing-detail.ts:163-165`; tên helper gây hiểu nhầm dù format giống nhau. **Fix:** dùng `updatedAtText(l.updatedAt)` hoặc đổi tên helper thành `dateTimeText`.

- **[minor]** `rentalhub-be/src/main/java/rentalhub_be/repository/PostRepository.java:37-39` - `keyword` được đưa thẳng vào `LIKE` mà không escape `%`, `_`, `\`. Đây không phải lỗi injection (đã dùng bind param), nhưng keyword `%` sẽ khớp toàn bộ và `_` khớp một ký tự, khác kỳ vọng tìm kiếm văn bản thường. **Fix:** escape wildcard trong service trước khi truyền xuống repository, hoặc thêm `ESCAPE` và helper escape.

- **[minor]** `rentalhub-be/src/test/java/rentalhub_be/services/impl/PostServiceImplTest.java:307-339` - Test list chỉ phủ happy path và keyword; chưa test clamp `size` (`<1`, `>MAX_PAGE_SIZE`), page âm, default size và sort `createdAt DESC, id DESC`. **Fix:** thêm các case này, verify `Pageable` được truyền xuống repository có sort/size đúng.

- **[minor]** `rentalhub-fe/src/app/owner/listing-detail/listing-detail.ts:128-130` - `imageCount` dùng `this.listing?.images.length`; nếu API trả thiếu `images`, getter ném lỗi runtime. Backend hiện luôn trả list rỗng nên chưa xảy ra, nhưng model là dữ liệu ngoài biên. **Fix:** `this.listing?.images?.length ?? 0` và tương tự ở các chỗ đọc `images`.

- **[minor]** `rentalhub-fe/src/app/owner/listing-list/listing-list.ts:94-104`, `rentalhub-fe/src/app/owner/listing-detail/listing-detail.ts:143-169`, `rentalhub-fe/src/app/owner/create-listing/create-listing.ts:336-341` - Các wrapper `listingStatusText`/`listingStatusTone`/`createdAtText` lặp lại ở nhiều component; phần lớn chỉ gọi một helper display. **Fix:** dùng shared display helper cho fallback ngày giờ và gán trực tiếp function reference (`readonly listingStatusText = listingStatusLabel`) để giảm wrapper.

- **[minor]** `rentalhub-fe/src/app/owner/listing-list/listing-list.ts:22-157`, `rentalhub-fe/src/app/owner/listing-detail/listing-detail.ts:27-218`, `rentalhub-fe/src/app/owner/room-detail/room-detail.ts:404-422` - Frontend của feature không có test tự động; repo có script `ng test`/Vitest nhưng không có file `.spec.ts` nào. Các nhánh search debounce/race, loading-empty-error, detail 404/403 và CTA theo active listing chỉ được kiểm tra tĩnh + build. **Fix:** thêm tối thiểu component tests cho list/detail và branch active-listing của room-detail; nếu chưa muốn mở rộng test suite, ghi rõ vào handoff là known limitation.

## AC traceability

Do không có spec, đây là AC suy ra từ yêu cầu người dùng.

| AC | Code | Proof | Result |
|---|---|---|---|
| AC-1: Sidebar có mục **Tin đăng** trỏ `/owner/listings`; bỏ mục **Đăng tin** riêng; list page có CTA **Tạo tin** | `sidebar.ts:39-44`; `app.routes.ts:77-82`; `listing-list.html:16-22` | Static review; `npx ng build` pass; không có frontend test | PASS (static) |
| AC-2: `GET /api/posts` trả danh sách tin đăng của owner, có phân trang, keyword, sort mới nhất trước | `PostController.java:80-89`; `PostServiceImpl.java:120-131`; `PostRepository.java:30-44` | `PostServiceImplTest.java:307-339` (happy path + keyword); clamp/sort chưa test | PASS core / PARTIAL proof |
| AC-3: `GET /api/posts/{postId}` trả aggregate listing + room + hostel + ảnh, chỉ owner được xem | `PostController.java:69-78`; `PostServiceImpl.java:91-104`; `PostMapper.java:30-52`; `PostDetailResponse.java:8-26` | `PostServiceImplTest.java:220-256` (service + ownership); mapper bị mock nên payload chưa được chứng minh | PARTIAL - major test gap |
| AC-4: `GET /api/posts/active?roomId=` trả tin active hoặc rỗng, chỉ owner | `PostController.java:58-67`; `PostServiceImpl.java:106-116`; `PostRepository.java:27-28` | `PostServiceImplTest.java:265-305` | PASS |
| AC-5: List page có card title/hostel/room/description/status/createdAt, search, phân trang, loading/empty/error | `listing-list.ts:22-157`; `listing-list.html:3-232`; `listing-list.css` | Static review; `npx ng build` pass; không có component test | PARTIAL - no automated proof |
| AC-6: Detail page có gallery, facts phòng, địa chỉ hostel, mô tả, status, timestamps, retry/back, route owner guard | `listing-detail.ts:27-218`; `listing-detail.html:1-263`; `listing-detail.css`; `app.routes.ts:89-94` | Static review; `npx ng build` pass; không có component test | PARTIAL - no automated proof |
| AC-7: Room detail hiện **Xem tin đăng** khi có active listing, ngược lại hiện **Đăng tin** | `room-detail.html:171-213`; `room-detail.ts:404-422` | Static review; `npx ng build` pass; nhánh lỗi API bị fallback sai | PARTIAL - major finding |
| AC-8: Sau khi tạo tin, success screen có link **Xem tin đăng** | `create-listing.html:26-32`; `create-listing.ts:650-653` | Static review; `npx ng build` pass | PASS (static) |

## Gate evidence

- `mvn -q verify` (backend): **PASS**, exit 0. `PostServiceImplTest`: 17 tests, 0 failures/errors; toàn bộ suite không có failure/error.
- `npx ng build` (frontend): **PASS**, exit 0. Sinh chunk `listing-list` và `listing-detail`; không có lỗi template/type.
- `git diff --check`: **PASS**, exit 0; chỉ có warning CRLF của Git, không có whitespace error.
- Không chạy backend server/DB/API thật; không có kiểm chứng end-to-end bằng tài khoản OWNER. Không thay đổi DB.

## Deferred minor findings (must appear in the handoff document)

- Link back/cancel của create-listing vẫn trỏ `/owner/hostels` thay vì `/owner/listings`.
- Fallback back-link của listing-detail khi lỗi trỏ `/owner/hostels`, không trỏ `/owner/listings`.
- Hai action "Xem phòng"/"Quản lý ảnh" trong listing-detail cùng một đích; nhãn "Quản lý ảnh" chưa chính xác.
- Footer listing-detail dùng `createdAtText` cho `updatedAt`.
- Wildcard `%`/`_` trong keyword search chưa được escape.
- Thiếu test clamp page-size/sort ở `PostServiceImplTest`.
- `imageCount` chưa optional-chain `images`.
- Wrapper display helper lặp ở ba component.
- Frontend không có test tự động; chỉ có static review + build.

## Notes / residual risks

- **Không có spec:** AC được suy ra từ yêu cầu người dùng; nếu có spec chính thức, cần đối chiếu lại trước khi commit.
- **Không có commit range:** report dựa trên working tree chưa commit; không xác nhận được thay đổi nào đã có từ trước.
- **GEMINI.md lệch repo:** file mô tả backend restaurant/Next.js, trong khi repo là RentalHub Spring Boot + Angular. Gate frontend được áp dụng là `npx ng build` từ `rentalhub-fe`, không phải gate Next.js trong GEMINI.md.
- **Không kiểm tra DB/API live:** chưa xác minh dữ liệu thật, chưa xác minh ảnh trả về từ ImgBB, chưa xác minh phân quyền end-to-end. Đây là giới hạn của review read-only, không phải bằng chứng feature chạy đúng.
- **Không đổi schema:** feature chỉ thêm query/read DTO; không cần migration. Không có migration nào được tạo trong scope này.
