# FEAT-ai-chat-history-controls - Điều khiển lịch sử chat AI

## 1. Problem and goal
Khi renter mở trang AI tìm phòng, lịch sử mới nhất được tải nhưng khung chat không luôn hiện lượt cuối sau khi khôi phục. Người dùng cũng chưa có thao tác xóa hội thoại đã lưu. Mục tiêu là đưa khung chat tới tin nhắn mới nhất sau khi tải xong và cho phép xóa toàn bộ hội thoại đang mở.

## 2. Users and use cases
- Người thuê mở AI tìm phòng để tiếp tục hội thoại gần nhất.
- Người thuê muốn xóa hội thoại đang mở và bắt đầu chat mới, không còn ngữ cảnh cũ.

## 3. Scope
### 3.1 In scope
- Tự cuộn khung lịch sử tới cuối khi tải xong hội thoại mới nhất.
- Xóa toàn bộ lịch sử hội thoại AI đã lưu của chính người dùng, bao gồm các tin nhắn; đây là lịch sử duy nhất được quản lý trong khung AI hiện tại.
- Cập nhật giao diện sau xóa thành trạng thái chat trống, sẵn sàng hỏi mới.

### 3.2 Out of scope
- Danh sách/chuyển đổi nhiều hội thoại hoặc xóa một tin nhắn riêng lẻ.
- Khôi phục hội thoại đã xóa, xóa tài khoản, thay đổi thời hạn lưu dữ liệu.
- Thay đổi cách phân trang kết quả tìm phòng, nội dung AI hoặc chat chủ trọ–người thuê.

## 4. Functional requirements
- **FR-1:** Khi tải thành công lịch sử mới nhất lúc mở trang, giao diện phải khôi phục hội thoại rồi cuộn vùng lịch sử tới cuối để lượt/tin nhắn mới nhất nằm trong vùng nhìn thấy. Không cuộn trước khi nội dung được render.
- **FR-2:** Có điều khiển xóa lịch sử trong khung AI; trước khi xóa phải yêu cầu xác nhận rõ thao tác xóa toàn bộ lịch sử AI đã lưu.
- **FR-3:** Chỉ xóa toàn bộ hội thoại AI và tin nhắn của người dùng đã xác thực; thao tác backend phải nguyên tử. Sau thành công, frontend xóa conversation id đang giữ, xóa các lượt đang hiển thị, và cho phép tạo cuộc trò chuyện mới không dùng ngữ cảnh cũ. Backend phải phối hợp xóa với các thao tác tìm kiếm đồng thời để search đã hoạt động trước khi xóa không thể lưu lại hội thoại sau khi DELETE hoàn tất; frontend cũng phải bỏ qua response search cũ.
- **FR-4:** Trong lúc xóa, ngăn gửi câu hỏi hoặc kích hoạt lặp thao tác xóa. Khi xóa thất bại, giữ nguyên nội dung/conversation hiện tại và hiển thị lỗi có thể hiểu được cùng cách thử lại.

## 5. Acceptance criteria
- **AC-1 (FR-1):** Với lịch sử có nhiều lượt làm nội dung cao hơn vùng hiển thị (`scrollHeight > clientHeight`), sau khi GET lịch sử hoàn tất và lượt cuối được render, vùng lịch sử ở vị trí cuộn cuối: `abs(scrollTop + clientHeight - scrollHeight) <= 1px` (tương đương `scrollTop` bằng `scrollHeight - clientHeight`, trong sai số tối đa 1 px). Với lịch sử rỗng không phát sinh lỗi.
- **AC-2 (FR-2):** Giao diện có nút xóa lịch sử AI; kích hoạt nút hiển thị xác nhận nêu rõ xóa toàn bộ và không thể hoàn tác. Hủy xác nhận không gửi request và không đổi lịch sử.
- **AC-3 (FR-3):** DELETE endpoint thành công xóa mọi hội thoại AI cùng tin nhắn của user; tải lại danh sách/history trả danh sách rỗng. Frontend chuyển về trạng thái chat trống và xóa conversation id. Tin nhắn gửi tiếp theo tạo hội thoại mới, không kế thừa tiêu chí/ngữ cảnh cũ. Response tìm kiếm khởi chạy trước khi xóa hoàn tất bị bỏ qua trên frontend.
- **AC-4 (FR-3):** Request DELETE không xác thực bị từ chối. DELETE chỉ xác định user qua principal, không nhận conversation ID hay user ID; vì vậy không có trường hợp ID hội thoại khác chủ hoặc ID không tồn tại trong contract của endpoint này. Dữ liệu của user khác không bị thay đổi.
- **AC-6 (FR-3):** Điều phối phải dùng khóa hàng dùng chung trong MySQL, không phải mutex/gate chỉ tồn tại trong process. Mọi instance của service dùng cùng database: mỗi transaction `POST /api/ai/room-search` lấy khóa `PESSIMISTIC_WRITE` trên hàng `Users` của principal trước khi đọc/tạo conversation hoặc ghi message, và giữ khóa tới commit/rollback của toàn transaction `search`; nếu không lấy được ngay do transaction khác đang giữ thì không chờ, trả HTTP 409 retryable và không ghi lịch sử. DELETE lấy cùng khóa theo cách chờ, giữ khóa trong toàn transaction xóa và chỉ thành công sau commit. Search đã lấy khóa trước DELETE phải commit/rollback trước khi DELETE lấy khóa và xóa dữ liệu; search mới khi DELETE đang giữ khóa trả 409, không đợi để ghi sau DELETE. Sau commit DELETE, search mới được phép. Khóa hàng `Users` hiện có thể dùng qua `UserRepository.findByIdForUpdate`; có thể thêm timeout/biến thể truy vấn MySQL để đạt hành vi không chờ của search. Mọi đường persist lịch sử phải tuân cùng hợp đồng.
- **AC-5 (FR-4):** Khi request xóa đang chờ, nút xóa bị vô hiệu hóa/đánh dấu đang xử lý và gửi câu hỏi không được thực hiện. Với lỗi mạng hoặc lỗi máy chủ, nội dung vẫn được giữ, trạng thái pending được gỡ và người dùng thấy thông báo lỗi cùng khả năng thử lại.

## 6. Data and API contract
- API hiện tại nằm dưới `/api/ai/room-search`; lịch sử và chi tiết dùng `GET /history` và `GET /history/{conversationId}`. Bổ sung:
- `DELETE /api/ai/room-search/history` — xóa toàn bộ lịch sử AI của principal hiện tại; yêu cầu không có body; trả `200` theo envelope `SuccessResponse<Void>` kể cả khi không có lịch sử (idempotent). Lỗi dùng `ErrorResponse` hiện hành.
- Backend lấy userId từ principal, không nhận userId/conversationId từ client; xóa các `AiSearchMessages` và `AiSearchConversation` thuộc user đó trong cùng transaction (quan hệ entity hiện không khai báo cascade). Không xóa favorite, tài khoản hoặc dữ liệu tìm kiếm ngoài hội thoại. Yêu cầu không xác thực bị từ chối. Search và DELETE phải phối hợp xuyên instance bằng khóa hàng MySQL trên `Users` (có thể tái sử dụng `UserRepository.findByIdForUpdate`): search lấy khóa không chờ trước mọi truy cập conversation và giữ đến commit; nếu không lấy được ngay thì trả 409 retryable, không persist. DELETE lấy khóa theo chế độ chờ và giữ qua transaction xóa. Khóa không được nhả trước commit/rollback; không dùng khóa JVM làm cơ chế bảo đảm. Thứ tự này bao phủ toàn bộ khoảng từ trước khi `search` đọc/tạo conversation tới commit, để search được chấp nhận trước DELETE hoàn thành trước khi DELETE có thể xóa, và search cạnh tranh sau khi DELETE giữ khóa bị từ chối.
- Sau xóa, lần gửi kế tiếp không truyền conversationId cũ; vì user không còn hội thoại nào, cơ chế tạo hội thoại mới hiện có (`resolveConversation`) bắt đầu ngữ cảnh mới.

## 7. UI/UX behaviour (if applicable)
- Tái sử dụng vùng `#history` với `role="log"` trong `rentalhub-fe/src/app/renter/ai-search/ai-search.html` và cơ chế `scrollToEnd(true)` hiện có trong `ai-search.ts`; cuộn tức thời sau khi khôi phục, không cuộn qua animation.
- Đặt điều khiển xóa gần tiêu đề hội thoại AI. Giữ hành vi chat và composer hiện tại. Sau xóa hiển thị intro/câu hỏi mẫu như trạng thái không có lịch sử; thông báo lỗi đặt trong vùng có thể nhận biết bằng trình đọc màn hình.

## 8. Edge cases and error handling
- Lịch sử không tồn tại/trống: DELETE idempotent, trả thành công; UI vẫn để chat mới.
- Mất mạng, timeout, 5xx: không xóa lạc quan; giữ nội dung, cho thử lại.
- Xóa đồng thời ở tab khác: DELETE idempotent, xác nhận trạng thái rỗng thành công; UI chuyển về chat mới sau phản hồi.
- Tin nhắn mới hoặc request tìm kiếm đang chạy: khi bắt đầu xóa, vô hiệu hóa thao tác gửi; khóa hàng MySQL khiến DELETE chờ search đã lấy khóa hoàn tất rồi xóa kết quả persist của chúng, đồng thời search cạnh tranh không lấy được khóa phải nhận 409 và không persist; không cho response cũ làm sống lại conversation đã xóa. Response không đồng bộ phải bị bỏ qua sau khi xóa thành công.
- Lỗi quyền: không sửa dữ liệu; hiển thị lỗi chung, không lộ chủ sở hữu hội thoại.

## 9. Reuse plan
- Frontend: `AiSearchComponent`, `turns`, `conversationId`, `busy`, `history` viewChild và `scrollToEnd` trong `rentalhub-fe/src/app/renter/ai-search/ai-search.ts`; `HttpService` trong `rentalhub-fe/src/app/services/http-service.ts`; `ToastService` và `describeLoadError`.
- Backend: `AiSearchController`, `AiRoomSearchService.requireOwnedConversation`, `AiSearchConversationRepository`, `AiSearchMessageRepository`, `SuccessResponse` / `ErrorResponse` và `AppException` hiện có. Không tạo cơ chế xác thực hoặc envelope mới.
- Kiểm thử theo cấu trúc `rentalhub-fe/src/app/renter/ai-search/ai-search.spec.ts` và kiểm thử service/controller backend hiện có.

## 10. Non-functional requirements
- Xóa hội thoại và tin nhắn phải có tính nguyên tử; không để lại hội thoại không có tin nhắn do xóa dở.
- Không chấp nhận conversation id từ UI như bằng chứng quyền sở hữu; mọi đọc/xóa đều phải kiểm tra user xác thực.
- Scroll không được làm mất nội dung hoặc thay đổi thứ tự lịch sử.

## 11. Test and verification plan
- Frontend: kiểm tra scroll tới cuối sau khi mở history bất đồng bộ; trạng thái history rỗng; xác nhận hủy/đồng ý; trạng thái pending; lỗi xóa giữ nguyên lượt; gửi câu hỏi sau xóa không gửi conversationId cũ.
- Backend: kiểm thử service xóa nguyên tử mọi conversation/messages của user hiện tại mà không ảnh hưởng user khác; xóa lịch sử rỗng idempotent; controller xác thực và contract HTTP 200. Kiểm thử concurrency phải dùng hai application context/instance service riêng biệt nhưng cùng MySQL database chia sẻ, không dựa trên cùng JVM lock: (1) giữ transaction search sau khi lấy khóa hàng và trước commit; xác minh DELETE ở instance kia bị chờ, sau khi search commit thì DELETE xóa hết và GET history rỗng; (2) khi DELETE giữ khóa, search từ instance khác trả 409 mà không tạo conversation/message; (3) search sau commit DELETE được chấp nhận và tạo hội thoại mới. Đồng bộ hóa test phải xác định (barrier/latch), chứng minh DELETE không hoàn tất trước transaction search được chấp nhận, và không có lịch sử từ search cũ sau commit DELETE. Nếu test hiện chỉ dùng DB giả/embedded không có ngữ nghĩa khóa MySQL tương đương, bổ sung integration test trên MySQL tương thích InnoDB.
- Chạy bộ test frontend tương ứng và `mvn -q verify` trong `rentalhub-be` theo cổng dự án.

## 12. Open questions and assumptions
- Giả định nhỏ nhất: “xóa chat history từ chat box” nghĩa là xóa toàn bộ lịch sử AI đã lưu cho tài khoản (không phải một tin nhắn riêng); khung hiện chỉ mở hội thoại mới nhất và không có danh sách chọn hội thoại. Search trong lúc DELETE đang khóa cổng là lỗi 409 có thể thử lại; không thay đổi contract tìm kiếm ngoài trường hợp xung đột concurrency này.
