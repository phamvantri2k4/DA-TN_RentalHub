# FEAT-ai-search-chat-relevance - Tìm kiếm AI đúng địa điểm và cải thiện khung chat

## 1. Vấn đề và mục tiêu

AI Search có thể bỏ sót bài đăng công khai ở TP. Hồ Chí Minh khi geocoder/toạ độ không đáng tin, hoặc xếp hạng cao phòng ở thành phố khác vì nội dung ngữ nghĩa trùng từ khoá. Hiện embedding đã chứa tiêu đề, mô tả, địa chỉ và tiện ích, nhưng truy xuất ứng viên/điểm cuối chưa bảo đảm ranh giới địa điểm và mức liên quan theo từng trường. Khung chat cũng cần gọn, dễ đọc và thao tác hơn trên màn hình nhỏ.

Mục tiêu: giữ địa điểm được nêu rõ là điều kiện bắt buộc; tìm và xếp hạng theo dữ liệu bài đăng/phòng/nhà trọ/tiện ích; không để văn bản tiêu đề hay tiện ích ghi đè địa chỉ trái ngược; chỉnh UI khung chat tìm phòng ở phạm vi nhỏ, không thay đổi chức năng lịch sử.

## 2. Người dùng và trường hợp sử dụng

- Người thuê tìm phòng bằng câu tự nhiên, ví dụ “phòng ở Hồ Chí Minh”, “phòng có máy lạnh gần …”.
- Người thuê muốn kết quả có nội dung liên quan trong tiêu đề, mô tả, địa chỉ hoặc tiện ích, không phải chỉ tương đồng chung chung.
- Người thuê dùng chatbot trên điện thoại và cần đọc câu trả lời, thẻ phòng, trạng thái trống/lỗi và gửi câu hỏi thuận tiện.

## 3. Phạm vi

### 3.1 Trong phạm vi

- Sửa trích xuất/chuẩn hoá vị trí và truy xuất/xếp hạng AI Search để địa điểm tường minh là ranh giới cứng.
- Dùng bằng chứng địa danh từ `Hostel.address`, `Hostel.ward`, `Hostel.province` để giữ listing đúng địa điểm dù thiếu/toạ độ sai; không dùng `Post.title`, mô tả hay tiện ích làm bằng chứng địa điểm.
- Tăng độ liên quan từ khoá trên tiêu đề tin, tên/mô tả phòng, mô tả tin, tên/địa chỉ/ward/province nhà trọ và tiện ích đã lưu trong `RoomAmenities`/`Amenities`.
- Làm gọn, dễ dùng hơn phần hiển thị kết quả và ô nhập trong trang AI Search hiện có.
- Kiểm thử service/logic và component đã có; không đổi endpoint hay schema nếu không cần.

### 3.2 Ngoài phạm vi

- Xoá lịch sử/hội thoại, thay đổi chính sách lưu lịch sử hoặc API chat.
- Tìm POI, lập taxonomy hành chính mới, thêm bảng alias địa danh/tiện ích hoặc dịch vụ geocoding mới.
- Dùng title/description/amenities để “cứu” kết quả khi địa chỉ nói địa điểm khác.
- Đổi schema/di chuyển dữ liệu, thêm dịch vụ tìm kiếm bên ngoài, ANN/vector database hoặc thay provider LLM/embedding.
- Refactor toàn bộ trang chat hoặc thay đổi các chức năng yêu thích, phân trang, mở lại hội thoại.

## 4. Yêu cầu chức năng

- **FR-1 — Địa điểm tường minh là hard boundary.** Khi người dùng nêu địa điểm, không trả kết quả thuộc địa điểm khác. Geocoder/bbox và toạ độ hostel là tín hiệu bổ trợ, không phải điều kiện duy nhất để một listing được xác nhận ở địa điểm đó. Phạm vi bằng chứng địa điểm chỉ gồm các trường địa chỉ có cấu trúc `Hostel.address`, `Hostel.ward`, `Hostel.province`; tuyệt đối không tính title, description, tên nhà trọ hoặc amenities là bằng chứng khớp địa điểm. Nếu dữ liệu địa chỉ thể hiện địa điểm yêu cầu thì cho phép listing qua kể cả thiếu/toạ độ sai; nếu không có bằng chứng địa chỉ khớp thì không được đưa listing khác địa điểm vào chỉ vì vector/keyword match. Không nới sang thành phố khác khi không tìm thấy kết quả.
- **FR-2 — Khớp địa điểm theo cụm từ, không theo từng trường riêng.** Chuẩn hoá tiếng Việt không dấu/chữ thường và alias địa danh hiện có (ví dụ HCM/TPHCM/Sài Gòn → Hồ Chí Minh). Loại token hành chính chung/stopword như logic hiện có. Với cụm địa danh còn lại, mọi token có nghĩa phải xuất hiện trong chuỗi ghép `address + ward + province` sau chuẩn hoá; token có thể nằm ở các trường khác nhau. Không bắt mọi token phải có trong từng trường. Việc khớp address không phụ thuộc vị trí từ trong chuỗi. Cụm chỉ còn từ chung không tạo location filter.
- **FR-3 — Structured hard filters không nhập nhằng với keyword.** Giá, diện tích và amenities chỉ là bộ lọc cứng khi được trích xuất có bằng chứng đáng tin theo `CriteriaGuard`, và amenity code có trong catalog hiện tại. Mọi điều kiện cứng được kết hợp AND với public scope và location. Amenities được yêu cầu dùng đúng semantics hiện tại “phải có tất cả amenity code được yêu cầu” nếu dữ liệu amenity có thể xác minh; trường hợp dữ liệu không thể xác minh tiếp tục theo thông báo/logic hiện tại, không giả định phòng có tiện ích. Từ khoá tự do là tín hiệu mềm để xếp hạng, không loại phòng chỉ vì thiếu một từ.
- **FR-4 — Độ liên quan văn bản xác định được và có phân biệt trường.** Với các ứng viên đã qua hard filters, chấm lexical relevance dựa trên từ/cụm từ trong keyword đã chuẩn hoá và văn bản người dùng đã rewrite (nếu có): title tin; tên + description phòng; description tin; tên/address/ward/province hostel; tên amenities đã join từ dữ liệu quan hệ thật. Độ khớp title, description, địa chỉ, tiện ích đều có thể đóng góp; địa chỉ chỉ được đóng góp relevance nếu không mâu thuẫn location gate. Tính coverage là số token nội dung query khớp ít nhất một trường chia số token nội dung; thưởng thêm exact phrase/coverage theo trường để ưu tiên match cụ thể. Điểm lexical được chuẩn hoá trong [0,1], có trọng số cố định theo cấu hình/hằng số trong code và được cộng như tín hiệu mềm vào reranking hiện có. Kết quả cuối phải xếp điểm giảm dần, rồi ID bài đăng tăng dần để tie-break. Không để semantic score một mình đưa một candidate kém khớp văn bản lên trên candidate khớp chính xác hơn khi cả hai đều qua hard filters.
- **FR-5 — Candidate retrieval/cap minh bạch, xác định.** Tập đầu vào xếp hạng chỉ gồm `Post` thuộc public scope (PUBLISHED, Room AVAILABLE, Hostel ACTIVE), qua toàn bộ hard filters (giá/diện tích/amenity/location). Với query có location, truy xuất cần OR các phương án tìm theo address text và bbox/toạ độ phù hợp để có thể lấy listing đúng địa chỉ nhưng thiếu hoặc lệch toạ độ; sau truy xuất, áp lại location gate trên address fields để loại listing có địa chỉ không khớp. Bbox/radius không thể loại listing đã khớp rõ theo address khi yêu cầu chỉ là city/province; nếu người dùng nêu bán kính cụ thể, radius vẫn là hard filter và listing thiếu/ngoài bán kính không được giả định phù hợp. Candidate cap là `AiSearchProperties.maxCandidates`; áp sau public scope và các hard filters, lấy tối đa cap theo thứ tự ổn định `createdAt DESC, id DESC`, rồi lexical/semantic rerank chỉ trong tập đó. Tổng kết quả, trang và `hasMore` phản ánh tập đã rerank này; không tuyên bố đã xét các ứng viên ngoài cap. Không làm broad retrieval chỉ từ vector rồi bỏ location gate.
- **FR-6 — Query text.** Request hiện tại giữ nguyên: `AiRoomSearchRequest(message, conversationId, page, size)`; response giữ nguyên `AiRoomSearchResponse`/`AiSearchCriteriaDto`. `criteria.location` phản ánh location sau guard/alias hiện hữu; `criteria.keyword` phản ánh keyword đã tách/guard. Keyword scoring dùng message/rewrite kết hợp criteria keyword sau khi bỏ phần location và filler, không biến câu hỏi chỉ địa điểm thành truy vấn keyword gây nhiễu. Endpoint và JSON hiện có không thêm field bắt buộc.
- **FR-7 — Khung chat gọn và rõ.** Tối ưu riêng `rentalhub-fe/src/app/renter/ai-search/ai-search.html` và `.css` (cùng component TS/spec nếu cần): giảm chiếm chỗ cố định của header/composer trên viewport hẹp; vùng lịch sử/kết quả cuộn độc lập; thẻ kết quả giữ thứ tự dễ quét (tên/giá/địa chỉ/thông tin chính); câu trả lời và trạng thái loading/error/no-result dễ phân biệt; ô nhập và nút gửi dùng được bằng bàn phím, nội dung không tràn ngang. Không bỏ thông tin hay thao tác hiện có, không thêm quản lý/xoá history.

## 5. Tiêu chí chấp nhận

- **AC-1 (FR-1, FR-2):** Với query “Hồ Chí Minh”/“HCM”, listing public có address/ward/province chứa đủ token Hồ Chí Minh được trả về dù hostel thiếu latitude/longitude hoặc tọa độ nằm ngoài bbox; listing có địa chỉ chỉ chứa Quy Nhơn không được trả về dù title, mô tả, tên hostel hoặc amenities chứa “Hồ Chí Minh”. Kiểm thử cả việc token nằm rải giữa address/ward/province.
- **AC-2 (FR-1, FR-5):** Khi query Hồ Chí Minh và geocoder/bbox trả rỗng hoặc tọa độ listing sai, listing có bằng chứng địa chỉ Hồ Chí Minh vẫn được cân nhắc; listing không có bằng chứng địa chỉ Hồ Chí Minh không được thêm bằng fallback toàn cục/vector. Khi query có bán kính, listing không có toạ độ hoặc ngoài bán kính bị loại.
- **AC-3 (FR-3):** Với query có giá/diện tích/amenity được guard xác nhận, candidate không đạt bất kỳ hard filter nào không xuất hiện bất kể lexical/semantic score; keyword mềm không khiến truy vấn “Hồ Chí Minh” bị lọc theo mọi từ trong câu hoặc thành phố khác.
- **AC-4 (FR-4):** Unit test chứng minh keyword xuất hiện trong từng nhóm trường title, mô tả, địa chỉ và amenities làm tăng lexical relevance; exact/coverage phù hợp được xếp trên chỉ-match ngữ nghĩa chung; tie có thứ tự ID ổn định. Amenity được lấy từ quan hệ Amenity thật, không dùng nội dung LLM tự sinh.
- **AC-5 (FR-5):** Test candidate retrieval xác nhận public scope + hard filters được áp trước cap, cap không vượt `maxCandidates`, sort cap `createdAt DESC, id DESC`, reranking không thêm candidate ngoài tập và phân trang/tổng số nhất quán.
- **AC-6 (FR-6):** API request/response không đổi hình dạng; các test hiện có về page>0 dùng lại đúng tiêu chí trang đầu, conversation history và snapshot tiếp tục hoạt động.
- **AC-7 (FR-7):** Component tests và kiểm tra responsive ở chiều rộng 320px và desktop xác nhận composer/submit không tràn hoặc bị che, history cuộn riêng, câu trả lời loading/error/no-result cùng danh sách kết quả hiển thị được; mọi nút thao tác hiện có vẫn hoạt động. Không có hành động xoá history mới.

## 6. Dữ liệu và hợp đồng API

- Nguồn sự thật là `Posts`, `Rooms`, `Hostels`, `RoomAmenities`, `Amenities`; chỉ public scope từ các bảng chính được trả về. `PostSearchDocuments` chỉ phục vụ embedding/RAG và không thay thế dữ liệu quan hệ.
- `Hostel` hiện có `address`, `ward`, `province`, latitude/longitude nullable; migration V9 đã bỏ `District`. Không thêm taxonomy/field/migration trong feature này.
- `PostSearchDocumentService.buildDocument` đã index `Post.title`, `Room.name`, mô tả tin/phòng, hostel name/address/ward/province, price/area và amenities. Thay đổi bộ dựng document/reindex chỉ được làm nếu test chứng minh field nào đang thiếu; mọi update phải dùng publisher/sync hiện có, không thêm index store.
- `AiRoomSearchRequest` và `AiRoomSearchResponse` giữ nguyên contract. Không thêm cờ “soft location”, danh sách match fields hoặc score lexical vào API trong phạm vi này. Lỗi/empty result theo response hiện tại.

## 7. Hành vi UI/UX

- Reuse component `rentalhub-fe/src/app/renter/ai-search/`; không tạo chat component thứ hai.
- Bảo toàn header, lịch sử đang hiển thị, nút tải thêm, retry/chỉnh câu hỏi, favorite, liên kết chi tiết, ví dụ prompt, thông báo và phân trang.
- Bố cục mobile tại 320px: composer luôn khả dụng mà không cần cuộn toàn trang; phần history/results là vùng cuộn; card co về một cột, text dài wrap; không buộc chiều rộng tối thiểu gây tràn ngang.
- Trạng thái loading, lỗi hội thoại, lỗi lượt tìm và không kết quả dùng nội dung/role semantic hiện có; focus bàn phím có thể nhìn thấy và label ô nhập/nút gửi được giữ nguyên.
- Desktop giữ bố cục hiện tại, nhưng giới hạn chiều rộng dòng văn bản/card để dễ đọc; không thay đổi điều hướng.

## 8. Trường hợp biên và xử lý lỗi

- Query rỗng/whitespace hoặc quá giới hạn: giữ validation hiện có; không phát truy vấn với keyword rỗng.
- Location không resolve được: dùng address text matching sau chuẩn hoá làm hard boundary; không thay bằng semantic-only search và không trả phòng địa điểm khác.
- Location chỉ có từ chung sau khi bỏ stopword: không tạo bộ lọc giả; giữ hành vi parser hiện có.
- Location text khớp một phần: mọi token địa danh có nghĩa phải khớp trong chuỗi address fields ghép; thiếu một token thì không được coi là match. Không áp yêu cầu token trên từng field.
- Geocoder lỗi/embedding provider unavailable/index thiếu hoặc sai model: theo fallback hiện tại; location gate vẫn phải chạy; lexical và dữ liệu chính phải tiếp tục trả kết quả hợp lệ.
- Amenity code không hỗ trợ hoặc dữ liệu amenity chưa xác minh: giữ cách phản hồi hiện tại; không biến keyword thông thường thành amenity hard filter.
- Không có candidate / không có trang yêu cầu: trả danh sách rỗng, tổng số 0 hoặc trang rỗng theo contract hiện tại; không nới địa điểm tự động.
- Candidate count vượt cap: chỉ rerank tập cap có thứ tự ổn định; không báo total như thể là count toàn bộ database.
- UI lỗi mở history/conversation hoặc lỗi request: giữ retry hiện hữu, không làm mất draft/các lượt chat đang hiển thị.

## 9. Kế hoạch tái sử dụng

- Backend: `AiRoomSearchService` location resolution, `PostSearchSpecifications` public scope/structured filters/address match, `CriteriaGuard`, `VietnameseTextNormalizer`, `PostSearchDocumentService`, `HybridRetriever`, `Reranker`, repository quan hệ hiện có. Thêm logic lexical nhỏ vào reranker/AI search hiện hữu thay vì dịch vụ/index thứ hai.
- Frontend: `AiSearchComponent`/template/style/test hiện có và các DTO HTTP hiện tại. Không sửa `chat/` thường hoặc lịch sử hội thoại.
- Migrations hiện tại đã tạo schema chính, AI documents và conversation history; dự kiến không cần migration mới.

## 10. Yêu cầu phi chức năng

- Không gọi LLM/geocoder thêm cho từng candidate. Lexical scoring chạy trong bộ ứng viên đã cap; không query database cho từng candidate (load amenities theo lô như hiện tại).
- Không đưa nội dung địa chỉ/amenity từ LLM vào nguồn sự thật hoặc hard filter. Không trả candidate sai public scope/location vì semantic/vector retrieval.
- Chuẩn hoá địa danh/từ khoá phải deterministic và dùng chung quy tắc tiếng Việt hiện có; tie-break deterministic.
- Không thêm package frontend/backend, cấu hình bắt buộc hay schema change.
- Phải giữ tương thích với snapshot lịch sử và phân trang hiện tại.

## 11. Kiểm thử và xác minh

- Backend unit/service tests trong `rentalhub-be/src/test/java/rentalhub_be/ai/search/AiRoomSearchServiceTest.java`, test criteria/parser/guard liên quan, và test mới của `PostSearchSpecifications`/reranker nếu cần: location đúng sai, alias HCM, thiếu/lệch toạ độ, khớp token liên trường, title giả địa điểm, hard filters, text relevance 4 nhóm, cap/tie/page.
- Cập nhật `PostSearchDocumentServiceTest` chỉ nếu indexing có thay đổi; xác nhận index chứa title, mô tả, address, amenities và amenity change đi qua pipeline sync hiện có.
- Frontend unit tests trong `rentalhub-fe/src/app/renter/ai-search/ai-search.spec.ts` cho trạng thái cơ bản và layout semantics/khả dụng nếu framework hỗ trợ; chạy kiểm tra thủ công viewport 320px và desktop.
- Chạy gate backend `mvn -q verify` tại `rentalhub-be/` và test/build frontend theo scripts trong `rentalhub-fe/package.json`. Kiểm thử không phụ thuộc dịch vụ LLM/geocoding trực tuyến.

## 12. Câu hỏi mở và giả định

- Giả định request cần dùng AI Search trong Angular app này; dù GEMINI.md mô tả backend và sibling frontend khác, repository hiện tại chứa cả `rentalhub-be/` và `rentalhub-fe/`, nên thay đổi API không cần dự án sibling.
- Giả định “địa chỉ thể hiện địa điểm” được kiểm chứng bằng normalized token match trên ba trường address/ward/province hiện có; không suy luận đơn vị hành chính từ title/mô tả hay xây hệ thống phân loại thành phố. Nếu dữ liệu address không có token đủ để xác nhận thì không thể tự chứng minh location bằng schema hiện tại.
- Trọng số lexical chính xác là quyết định triển khai, miễn cố định/deterministic, bounded [0,1], có ưu tiên exact/coverage như FR-4 và được chứng minh bằng test thứ hạng; không yêu cầu một con số cụ thể trong API.
- Không thay đổi kết quả vị trí theo yêu cầu radius: address có thể khôi phục listing thiếu/lệch toạ độ cho tìm kiếm thành phố, nhưng không thay thế phép xác minh radius.
