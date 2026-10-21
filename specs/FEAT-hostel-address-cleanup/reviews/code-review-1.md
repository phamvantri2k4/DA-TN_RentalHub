# Code review - FEAT-hostel-address-cleanup - attempt 1

Verdict: **CHANGES_REQUESTED**

## Scope reviewed

- Feature: bỏ `District` khỏi luồng `Hostels`, chuyển địa chỉ sang 2 cấp Tỉnh/Thành phố -> Phường/Xã/Đặc khu; cập nhật form tạo nhà trọ, bản đồ chọn vị trí và minimap.
- Backend: `ErrorCode`, `HostelStatus`, `HostelController`, `dto/hostels/*`, `Hostel`, `HostelMapper`, `HostelRepository`, `HostelService`, `HostelServiceImpl`, `V9__RemoveHostelDistrict.sql`, `HostelServiceImplTest`.
- Frontend: address model/service/parser, `address-fields`, `dropdown`, `location-map`, `location-picker`, `hostel-minimap`, `utils/map/*`, `owner/create-hostel`, hostel/location models, `HttpService`, route/sidebar/package/angular/styles changes.
- Không review các thay đổi auth/profile/account-deletion đang có sẵn trong working tree; chỉ review các điểm tích hợp của chúng với `AddressFields`/`address.ts`/`address.service.ts`. Không sửa code, không commit/push.

**Thiếu spec:** repo không có `specs/FEAT-hostel-address-cleanup/spec.md` và không có commit range. Vì vậy các AC dưới đây được suy ra từ yêu cầu của người dùng; AC-2 và AC-5 là AC suy luận, không phải AC đã được phê duyệt trong spec.

## Checks performed

1. **AC traceability:** đã lập bảng AC -> code -> test/verification bên dưới.
2. **Read whole files:** đã đọc toàn bộ các file feature mới/sửa, không chỉ hunk.
3. **DRY sweep:** phát hiện map options, `VIETNAM_CENTER`, geolocation và coordinate validation bị lặp ở 3 component map; đã ghi finding.
4. **Reimplementation check:** backend dùng đúng layering/response/error hiện có; không phát hiện duplicate response/error utility. Phần map chưa dùng hết shared helper hiện có.
5. **Dead code check:** `wide`/`is-wide` không có tác dụng; `location-picker` re-export type không dùng. `district` còn lại ở profile/admin là legacy có chủ đích, không phải dead code.
6. **Correctness/error/edge:** có blocker ở migration dữ liệu, marker không kéo được và minimap vẫn tương tác; partial-update branch thiếu test.
7. **Security:** endpoint tạo/sửa vị trí đều `hasRole('OWNER')`; update có kiểm tra owner; validation tọa độ/độ dài có ở DTO. Không thấy đường injection mới.
8. **Contract FE/BE:** request/response Hostels đã bỏ district ở cả hai phía; `npx ng build` pass.
9. **Tests/gates:** 48 backend test pass trong bản copy sạch; `mvn -q verify` trong repo bị chặn bởi process đang giữ jar (xem Gate evidence). Frontend không có spec test.
10. **Report:** report này ghi đủ findings, AC traceability và residual risks.

## Findings

### Blocker

- **[blocker]** `rentalhub-be/src/main/resources/db/migration/V9__RemoveHostelDistrict.sql:5-7` - Migration drop `District` nhưng không có bước backfill/normalize dữ liệu. DB local đã được sửa tay 4 dòng (6/7/8/23) sang `Tỉnh Gia Lai` / `Phường Quy Nhơn Nam`, nhưng artifact migration không tự làm được điều đó: DB khác sẽ mất giá trị `District` và có thể vẫn giữ địa chỉ 3 cấp cũ trong `Ward`/`Province`, trái yêu cầu giữ dữ liệu cũ và mô hình 2 cấp. **Fix:** thêm migration dữ liệu mới (V10 nếu V9 đã apply; phải hỏi người dùng trước khi tạo/sửa DB) để map/chuẩn hóa dữ liệu cũ trước khi drop, hoặc ghi rõ và bắt buộc bước pre-deploy data normalization. Không tạo bảng archive.

- **[blocker]** `rentalhub-fe/src/app/components/location-map/location-map.ts:354` và `:393` - Hai marker được tạo bằng `marker(..., { icon: ... })` nhưng không có `draggable: true`; do đó handler `dragend` tại `:357` và `:396` là dead code. UI tại `rentalhub-fe/src/app/owner/create-hostel/create-hostel.html:232` và comment của component vẫn ghi người dùng có thể kéo ghim. Người dùng không thể kéo ghim để chỉnh vị trí. **Fix:** thêm `draggable: true` cho cả hai chỗ tạo marker; khi `disabled` thì tắt `marker.dragging`; hoặc bỏ hẳn text/handler kéo ghim nếu chủ ý chỉ cho click.

- **[blocker]** `rentalhub-fe/src/app/components/hostel-minimap/hostel-minimap.ts:120-127` - Minimap chỉ tắt `zoomControl`, `scrollWheelZoom`, `doubleClickZoom`, `boxZoom`; các handler mặc định `dragging: true` và `touchZoom: true` vẫn bật, nên người dùng vẫn kéo bản đồ và pinch-zoom trên mobile. Minimap chưa read-only. **Fix:** thêm `dragging: false`, `touchZoom: false` (cân nhắc `tap: false`, `keyboard: false`), giữ các zoom handler hiện tại là false; đặt cursor mặc định thay vì cursor grab.

### Major

- **[major]** `rentalhub-fe/src/app/components/address-fields/address-fields.ts:32-33`, `rentalhub-fe/src/app/components/address-fields/address-fields.css:5-13`, `rentalhub-fe/src/app/owner/create-hostel/create-hostel.html:242` - Input `wide`, class `is-wide` và binding `[wide]="true"` không tạo ra layout khác: `.field-grid.is-wide` trùng hoàn toàn `.field-grid` (2 cột), media query cũng trùng; `field-street` đã span full row ở cả hai. Đây là API/CSS/binding dead code và comment "bố cục rộng" gây hiểu nhầm. **Fix:** hoặc implement layout rộng thực sự, hoặc xóa `wide`, `[class.is-wide]`, rule `.is-wide` và binding `[wide]="true"`.

- **[major]** `rentalhub-fe/src/app/components/location-map/location-map.ts:34,115-126,220-243,454-463`, `rentalhub-fe/src/app/components/location-picker/location-picker.ts:35,110-120,178-222,295-297`, `rentalhub-fe/src/app/components/hostel-minimap/hostel-minimap.ts:164-200,247-256` - Map setup, hằng số `VIETNAM_CENTER`, geolocation và kiểm tra tọa độ bị lặp giữa 3 component map mới. Đây không chỉ là style: minimap đã bỏ sót option read-only, chứng minh duplication đã gây lỗi. Repo đã có shared home `rentalhub-fe/src/app/utils/map/leaflet-map.ts`. **Fix:** gom `VIETNAM_CENTER`, `INTERACTIVE_MAP_OPTIONS`, `isValidCoordinates` và helper geolocation dùng chung vào `utils/map/leaflet-map.ts` (hoặc file map helper tương đương), rồi gọi từ cả 3 component.

- **[major]** `rentalhub-be/src/test/java/rentalhub_be/services/impl/HostelServiceImplTest.java:146-182` - Chỉ có test update đầy đủ cả address/ward/province; chưa có test cho nhánh partial update tại `HostelServiceImpl.java:76-86`. API cho phép chỉ gửi tọa độ và giữ nguyên địa chỉ cũ, đồng thời cho phép `ward` blank -> null. Nhánh này là behavior quan trọng nhưng chưa được chứng minh. **Fix:** thêm test coordinates-only (address/ward/province null) khẳng định dữ liệu cũ được giữ; thêm test blank `ward` -> null; nếu semantics là "blank = giữ nguyên" thì sửa code và test cho thống nhất.

### Minor

- **[minor]** `rentalhub-fe/src/app/components/location-map/location-map.ts:426-435` - `applyDisabledState()` chỉ tắt `dragging` và `doubleClickZoom`; khi form disabled/đang lưu, map vẫn còn `scrollWheelZoom`/`touchZoom`/`boxZoom`. **Fix:** tắt toàn bộ zoom/pan khi disabled hoặc dùng CSS overlay/pointer-events; nếu đã thêm marker draggable thì tắt luôn marker dragging.

- **[minor]** `rentalhub-fe/src/app/components/location-picker/location-picker.ts:25` - `export type { SelectedLocation }` không được consumer nào dùng; dead export. **Fix:** xóa dòng re-export, giữ import nội bộ.

- **[minor]** `rentalhub-fe/src/app/components/location-picker/location-picker.ts:232-263` - `searchAddress()` không abort fetch khi component bị destroy/đóng, nên response muộn vẫn cập nhật signal/error sau khi modal đã đóng. **Fix:** dùng `AbortController` và abort trong `ngOnDestroy`/`close`, đồng thời bỏ qua kết quả nếu `destroyed`.

- **[minor]** `rentalhub-fe/src/app/utils/address/address.ts:31-42` - Nhánh 3 segment hiện hiểu segment giữa là `ward`, nên địa chỉ legacy 3 cấp dạng `số nhà, quận/huyện, tỉnh` sẽ bị đọc thành phường/xã. Dữ liệu hiện tại đều 4 segment nên chưa mất dữ liệu thực tế, nhưng comment "địa chỉ cũ 3 cấp vẫn được tách" là quá rộng. **Fix:** nếu cần hỗ trợ legacy 3 segment, detect prefix quận/huyện hoặc dùng catalog; nếu không, ghi rõ giới hạn và giữ nguyên dữ liệu hiện có.

## AC traceability

| AC (inferred) | Code | Proof | Result |
|---|---|---|---|
| AC-1: Hostels schema/entity/DTO/response không còn `District`; DB cuối không còn cột District/archive; index và view 2 cấp | `V9__RemoveHostelDistrict.sql:3-7`; `Hostel.java:32-52`; `dto/hostels/*`; `HostelMapper.java` | DB query: 0 cột `District`, 0 bảng legacy/archive; index `IX_Hostels_Location = (Province,Ward)`; view `AvailablePosts` không chứa `District`; Flyway V9 success | PASS |
| AC-2: Dữ liệu Hostels cũ được giữ và chuẩn hóa 2 cấp, không mất địa chỉ ngoài ý muốn | `V9__RemoveHostelDistrict.sql:5-7` | Local 4 dòng 6/7/8/23 đã được sửa tay sang Gia Lai/Quy Nhơn Nam; migration không backfill | **NOT COVERED** - blocker |
| AC-3: OWNER tạo hostel với address/ward/province/tọa độ; backend lưu và trả response 2 cấp | `HostelController.java:31-39`; `HostelServiceImpl.java:36-53`; `CreateHostelRequest.java`; `HostelMapper.java` | `HostelServiceImplTest.java:53-143` (2 test create) | PASS |
| AC-4: OWNER cập nhật vị trí; chỉ owner của hostel; partial update giữ dữ liệu cũ | `HostelController.java:42-51`; `HostelServiceImpl.java:57-86` | `HostelServiceImplTest.java:146-217`; ownership test có, partial/null branch không có | **PARTIAL** - major test gap |
| AC-5: Form 2 cấp, normalize legacy ward; map geocode/reverse geocode; form/picker zoom bằng chuột/touchpad; kéo ghim; minimap read-only | `address-fields*`; `address.service.ts`; `create-hostel.*`; `location-map.ts`; `location-picker.ts`; `hostel-minimap.ts` | `npx ng build` pass; static code review; drag/minimap sai | **FAIL** - 2 blocker |
| AC-6: Không dead code trong feature; legacy district chỉ còn profile/admin | `address-fields.ts:27-28`; `address.ts`; `AddressService`; `hostel-minimap`; `location-picker` | Grep: backend Java không còn district; frontend district chỉ ở profile/admin/legacy utils; `wide` và re-export vẫn dead | **FAIL** - major/minor |
| AC-7: Gate backend/frontend pass, migration apply sạch | build/test/migration | 48 test pass ở clean copy; `ng build` pass; Flyway V9 success; exact repo verify bị jar lock | **PASS with environment note** |

## Gate evidence

- `npx ng build` (frontend): **PASS**.
- `mvn -q verify` chạy trong bản copy sạch của `rentalhub-be` (cùng source): **PASS**, 48 test (3 scheduler + 8 auth + 6 hostel + 31 user), 0 failure/error, tạo được `rentalhub-be-0.0.1-SNAPSHOT.jar`.
- `mvn -q verify` chạy trực tiếp trong repo: test pass nhưng bước `spring-boot:repackage` fail vì process `java` đang chạy giữ `target/rentalhub-be-0.0.1-SNAPSHOT.jar`; đây là lỗi môi trường, không phải lỗi source. Không kill process của người dùng trong review read-only.
- `git diff --check`: không có lỗi whitespace; chỉ có warning CRLF của Git.
- DB local:
  - `information_schema.COLUMNS` với `COLUMN_NAME='District'`: **0**.
  - bảng legacy/archive: **0**.
  - `IX_Hostels_Location`: **Province, Ward**.
  - `AvailablePosts`: `LOCATE('District', VIEW_DEFINITION) = 0`.
  - Flyway history: V9 success.
  - Hostels 6/7/8/23: `Tỉnh Gia Lai` / `Phường Quy Nhơn Nam`.

## Notes / residual risks

- `Users.Address` vẫn là địa chỉ 3 cấp cũ; nằm ngoài phạm vi bảng `Hostels` và chưa được sửa. `AddressFields.district` còn cần cho profile/admin legacy, không phải dead code.
- `AvailablePosts` không có consumer Java trong repo; đây là view có sẵn, được giữ để không phá schema ngoài phạm vi. Không nên xóa chỉ vì review dead-code nếu chưa xác nhận consumer bên ngoài.
- `HostelStatus.INACTIVE`/`SUSPENDED` hiện chưa dùng nhưng khớp `CK_Hostels_Status` và model trạng thái; không coi là dead code chắc chắn.
- `V1__InitialSchema.sql` vẫn chứa `District` (dòng 62/581/615) là migration lịch sử; không sửa vì đã apply/checksum. Schema cuối đã sạch qua V9.
- `location-picker` có race nhỏ: nếu search result được chọn trước khi Leaflet import xong, marker có thể chưa được vẽ; chưa xử lý.
- Không có `spec.md`, không có commit range; report này dựa trên working tree và AC suy luận. Các thay đổi auth/profile/account-deletion không thuộc phạm vi review này.
