# FEAT-chat-improvements - Hoàn thiện trải nghiệm chat

## 1. Problem and goal

Người dùng phản ánh trang Tin nhắn khó sử dụng và việc chọn hội thoại đôi lúc bị xáo trộn. Frontend hiện dùng chung `ChatStateService` cho `/chat` và widget, làm mới dữ liệu theo polling 3 giây, nhưng các phản hồi bất đồng bộ có thể ghi đè trạng thái mới hơn; thứ tự danh sách và lịch sử cũng đang dựa trực tiếp vào thứ tự API. Mục tiêu là giữ lựa chọn và thứ tự hội thoại ổn định, chuyển đúng hội thoại, đồng thời làm rõ bố cục và trạng thái giao diện theo quy ước quen thuộc của ứng dụng nhắn tin.

## 2. Users and use cases

- Người thuê và chủ trọ mở Tin nhắn, tìm/chọn hội thoại, đọc và gửi tin.
- Người dùng mở chat từ nút Tin nhắn ở menu hoặc từ một tin đăng.
- Người dùng chat qua widget gọn khi đang ở trang khác.

## 3. Scope

### 3.1 In scope

- Ổn định thứ tự hội thoại theo hoạt động mới nhất và ngăn phản hồi cũ làm sai hội thoại đang chọn hoặc nội dung đang hiển thị.
- Hoàn thiện bố cục, khả năng đọc, thao tác chọn/quay lại và co giãn trên trang chat lẫn widget.
- Trạng thái tải, rỗng, lỗi và gửi lỗi có nội dung cùng thao tác thử lại phù hợp.
- Duy trì đồng bộ unread badge, preview tin mới và trạng thái đã đọc bằng API hiện có.

### 3.2 Out of scope

- Thay đổi backend, endpoint, request/response, phân trang API hoặc quyền truy cập.
- WebSocket/thời gian thực ngoài polling hiện có, gửi tệp/ảnh, emoji, tìm kiếm toàn văn phía server, trạng thái online/đã xem mới.
- Tải lịch sử vô hạn hoặc tải thêm trang; chỉ làm việc với trang hiện đang tải.
- Thay đổi luồng đăng nhập hay điều hướng ngoài luồng mở chat hiện có.

## 4. Functional requirements

- **FR-1 — Thứ tự danh sách:** hiển thị hội thoại theo hoạt động mới nhất giảm dần, dùng `updatedAt` và fallback `lastMessage.sentAt` rồi `createdAt`; khi gửi/nhận tin, hội thoại tương ứng cập nhật preview/thời gian và được đặt đúng vị trí. Hội thoại có thời gian không hợp lệ xếp sau hội thoại có thời gian hợp lệ, giữ thứ tự tương đối nếu hai thời gian bằng nhau.
- **FR-2 — Chọn hội thoại ổn định và quyền ưu tiên request:** lựa chọn hiện tại được quyết định đồng bộ bởi thao tác người dùng mới nhất; phản hồi không tự chọn hội thoại trừ khi thuộc thao tác `postId` đang chờ và chưa bị thao tác chọn khác thay thế. Lịch sử ban đầu chỉ áp dụng khi cả conversation ID và generation tải lịch sử còn hiện hành. Với polling cùng conversation, nếu tải ban đầu còn chờ thì polling không ghi state; sau đó polling chỉ áp dụng nếu generation lựa chọn vẫn trùng, và hợp nhất theo ID với dữ liệu mới hơn mà không ghi đè tin gửi từ client. Danh sách chỉ được thay bởi lần tải danh sách chủ động mới nhất hoặc snapshot polling có generation mới nhất; lỗi/kết quả cũ không được đổi loading/error mới hơn. Đánh dấu đã đọc chỉ cập nhật unread sau thành công và nếu ID vẫn có trong danh sách; không đổi lựa chọn hay nội dung lịch sử. Gửi chỉ cập nhật sau thành công cho đúng conversation; nếu đổi conversation trong lúc gửi, vẫn cập nhật preview của conversation nguồn, không thêm tin vào lịch sử conversation khác. Mỗi lần gửi chụp conversation nguồn, nội dung draft gửi đi và revision draft. Chỉ xóa draft sau response thành công có message hợp lệ nếu conversation nguồn vẫn đang được chọn, nội dung draft hiện tại vẫn bằng nội dung đã gửi, và revision chưa đổi; nếu người dùng nhập nội dung mới hoặc đổi hội thoại thì giữ nguyên draft mới. Polling không xóa draft. Mọi thao tác mới hơn cùng loại vô hiệu hóa tác động UI của callback cũ.
- **FR-3 — Lịch sử nhất quán:** tin nhắn trong trang và widget hiển thị theo thời gian gửi tăng dần; sau tải, polling, hoặc gửi thành công, không hiển thị trùng ID và tin vừa gửi nằm cuối lịch sử. Giữ logic cuộn xuống tin mới hiện có, không đổi nội dung bản nháp khi polling.
- **FR-4 — Trải nghiệm trang:** trang `/chat` dùng bố cục danh sách và khung hội thoại dễ phân biệt, nhận biết rõ hội thoại được chọn, có tìm kiếm client-side trên dữ liệu đã tải và nút quay lại danh sách phù hợp màn hình hẹp; các điều khiển có nhãn truy cập được.
- **FR-5 — Widget gọn:** widget tái sử dụng chung state, danh sách, composer và hành vi của trang chat; giới hạn kích thước/chiều cao để vừa viewport, nội dung cuộn trong widget, và có thể đóng/quay lại danh sách bằng điều khiển nhìn thấy được. Khi route `/chat` hoạt động, widget tiếp tục ẩn như hiện tại.
- **FR-6 — Phản hồi trạng thái:** cung cấp trạng thái tải/rỗng/lỗi riêng cho danh sách và lịch sử; lỗi tải danh sách hiển thị nút “Thử lại” gọi `loadConversations()`, lỗi lịch sử hiển thị nút “Thử lại” chỉ tải lại ID đang chọn. Lỗi polling giữ dữ liệu đang có, không thay bằng danh sách rỗng và không yêu cầu thao tác thử lại riêng. Khi gửi lỗi, giữ nguyên bản nháp và báo lỗi; khi gửi thành công với message hợp lệ, thêm tin một lần và cập nhật preview/thứ tự; chỉ xóa nội dung draft đã gửi nếu conversation nguồn vẫn được chọn và draft/revision hiện tại chưa đổi so với lúc gửi. Nếu response thành công nhưng thiếu `data` message hợp lệ, coi là lỗi gửi có thể phục hồi: giữ draft, không thêm tin hay cập nhật preview, báo lỗi và cho gửi lại. Không cho gửi nội dung chỉ có khoảng trắng hoặc gửi lặp trong lúc request đang chạy.
- **FR-7 — Mở từ tin đăng:** mở hội thoại bằng `postId` tiếp tục dùng API tạo/lấy hội thoại hiện có; khi đang xử lý hiển thị trạng thái chờ phù hợp, thành công mở đúng hội thoại. Lỗi hiển thị nút “Thử lại” cạnh thông báo. Thử lại dùng đúng `postId` ban đầu, giữ query parameter và danh sách hiện tại cho tới khi thành công; không phát sinh thao tác tạo song song cho cùng ý định mở. Thao tác chọn hội thoại khác hủy ý định chờ cũ, nên callback cũ không được đổi lựa chọn.

## 5. Acceptance criteria

- **AC-1 (FR-1):** Với danh sách có các `updatedAt` khác nhau và thiếu/null, kết quả được sắp giảm dần theo quy tắc fallback FR-1; sau gửi hoặc polling có hoạt động mới, hội thoại có hoạt động đó đứng trước hội thoại cũ hơn. Cùng timestamp giữ thứ tự ổn định.
- **AC-2 (FR-2):** Mô phỏng tải A chậm hơn chuyển chọn B: sau khi cả hai phản hồi hoàn tất, B vẫn được chọn và chỉ tin của B hiển thị. Khi lịch sử ban đầu của cùng ID còn chờ, polling không ghi đè nó; khi lịch sử đã tải, polling hợp nhất ID mà không xóa tin gửi gần đây. Danh sách chỉ nhận kết quả từ generation mới nhất; lỗi request cũ không thay trạng thái tải/lỗi mới. Mark-read thất bại không giảm unread; mark-read thành công chỉ giảm unread của ID tương ứng nếu ID còn trong list. Send response cập nhật preview của conversation nguồn, bất kể lựa chọn đã đổi, và không thay lịch sử conversation khác. Polling bắt đầu trước khi đổi lựa chọn không thể ghi đè lựa chọn mới.
- **AC-3 (FR-2, FR-3, FR-6):** Với API trả tin mới nhất trước, giao diện hiện từ cũ đến mới. Polling có ID đã có không tạo bản trùng; tin gửi thành công chỉ xuất hiện một lần ở cuối, cả widget và trang cùng phản ánh trạng thái. Nếu response gửi thành công chứa message hợp lệ và draft không đổi kể từ lúc gửi, khi conversation nguồn vẫn đang được chọn thì draft được xóa. Nếu người dùng đã nhập draft mới hoặc chuyển sang conversation khác, response cũ không xóa draft mới. Nếu response thành công thiếu `data` message hợp lệ, draft còn nguyên, không xuất hiện tin/preview giả và có lỗi gửi kèm thao tác gửi lại.
- **AC-4 (FR-4):** Trên viewport rộng, danh sách và khung chat cùng hiện; trên viewport hẹp, ban đầu hiện danh sách, chọn hội thoại hiện khung chat và nút quay lại trả về danh sách. Tìm kiếm lọc theo tên đối tác, tên tin đăng và tên nhà trọ trên dữ liệu đã tải; danh sách rỗng sau lọc có thông báo riêng.
- **AC-5 (FR-5):** Widget không vượt chiều rộng viewport ở 320px trở lên; phần danh sách/tin nhắn cuộn bên trong panel. Có thể mở hội thoại, gửi tin, quay lại danh sách và đóng; trạng thái chọn và dữ liệu được chia sẻ với trang `/chat`.
- **AC-6 (FR-6):** Lỗi danh sách có nút thử lại gọi lại tải danh sách; lỗi lịch sử có nút thử lại tải đúng conversation đang chọn. Poll lỗi không làm mất nội dung đã tải. Gửi whitespace không phát request; gửi lỗi giữ nguyên draft; response thành công thiếu message giữ draft và báo lỗi có thể phục hồi; response thành công với message hợp lệ chỉ xóa draft chưa đổi khi conversation nguồn vẫn đang chọn, đồng thời cập nhật đúng một preview/tin.
- **AC-7 (FR-7):** Từ `/chat?postId=<id>` khi người thuê tải xong, trạng thái chờ mở được thể hiện; thành công chọn hội thoại trả về từ API; lỗi hiển thị thông báo và nút thử lại. Bấm thử lại gửi lại cùng `<id>`, URL và danh sách hiện tại giữ nguyên tới thành công; chọn một hội thoại khác trước phản hồi sẽ vô hiệu hóa ý định tự chọn cũ.

## 6. Data and API contract

Không thay đổi contract. Tiếp tục dùng các thao tác hiện tại trong `HttpService`: lấy danh sách hội thoại với phân trang, lấy lịch sử, tạo/lấy hội thoại theo `postId`, gửi tin và PATCH đánh dấu đã đọc. Phản hồi danh sách/lịch sử tiếp tục là `ApiSuccess<PageData<...>>`; lịch sử API trả mới nhất trước và UI chuẩn hóa tăng dần. Dữ liệu hội thoại gồm `id`, `createdAt`, `updatedAt`, `lastMessage`, `unreadCount`; tin nhắn gồm `id`, `conversationId`, `sentAt`. Không yêu cầu thay đổi backend.

## 7. UI/UX behaviour (if applicable)

- Trang chính có vùng danh sách hội thoại (tìm kiếm, đối tác, tin đăng, preview, thời gian, unread) và vùng hội thoại (đối tác, ngữ cảnh tin đăng, lịch sử, composer gửi).
- Trên màn hình rộng giữ hai vùng cạnh nhau; màn hẹp dùng một vùng tại một thời điểm và có thao tác trở lại. Widget dùng cùng cấu trúc ở kích thước giới hạn.
- Nội dung tải/rỗng/lỗi trình bày trong đúng vùng, tránh trạng thái trống gây hiểu nhầm khi đang tải/lỗi. Nút gửi phản ánh trạng thái đang gửi. Composer là `<textarea>` tự tăng chiều cao tới tối đa 5 dòng rồi cuộn nội bộ; Enter gửi, Shift+Enter chèn dòng mới. Draft được giữ khi tải lại, lỗi gửi, hoặc chuyển qua polling; đóng widget không xóa draft.
- Không hiển thị trạng thái “đang hoạt động” nếu không có dữ liệu đáng tin cậy: trạng thái hiện tại là giả định, nên bỏ hoặc thể hiện thông tin đối tác tĩnh.

## 8. Edge cases and error handling

- Danh sách không có hội thoại, kết quả tìm kiếm rỗng, không có tin nhắn, hoặc metadata thời gian rỗng/sai định dạng.
- Chuyển hội thoại nhanh trong khi danh sách, lịch sử, đánh dấu đọc hoặc tạo hội thoại đang chờ; lỗi/response của yêu cầu cũ không được ảnh hưởng lựa chọn mới.
- Hai lần polling chồng lấn hoặc phản hồi polling đến sau request tải ban đầu: ưu tiên theo generation danh sách/selection được quy định tại FR-2; cùng conversation đang có initial load thì chờ initial response, sau đó poll kế tiếp cập nhật hợp nhất.
- Mark-read hoàn tất sau khi chuyển hội thoại hoặc sau khi list refresh: chỉ được cập nhật unread của conversation có ID tương ứng, không ảnh hưởng ID khác.
- Polling lỗi tạm thời giữ dữ liệu hiện có; lỗi tải danh sách/lịch sử cho phép tải lại. Lỗi đánh dấu đọc không tự xóa unread; lỗi gửi giữ draft.
- Gửi rỗng/whitespace, gửi liên tiếp khi đang chờ, API thành công nhưng thiếu data, tin mới trùng ID, hội thoại vừa tạo chưa có trong snapshot danh sách.
- Widget mở/đóng, đổi route hoặc thu hẹp viewport trong khi request đang chạy; state dùng chung không bị reset khi đóng widget.

## 9. Reuse plan

- Mở rộng `rentalhub-fe/src/app/services/chat-state.service.ts` làm nguồn duy nhất cho danh sách, hội thoại chọn, polling, tin nhắn và trạng thái request; tránh thêm state/service song song.
- Tái sử dụng `rentalhub-fe/src/app/chat/chat.ts`, `chat.html`, `chat.css` cho cả trang và compact mode; `ChatWidgetComponent` trong `rentalhub-fe/src/app/components/chat-widget/` chỉ quản lý mở/đóng và khung widget.
- Tái sử dụng model `rentalhub-fe/src/app/models/chat.model.ts`, `HttpService`, `ChatBadgeService`, `describeLoadError` và các tiện ích ngày hiện có. Không tạo API hay model trùng.

## 10. Non-functional requirements

- Thay đổi chỉ trong frontend; không thêm dependency hoặc request mạng mới ngoài retry do người dùng chủ động.
- Bảo đảm keyboard operation, nhãn điều khiển có ý nghĩa, focus nhìn thấy được, thông báo lỗi/loading có semantics phù hợp.
- Bố cục sử dụng được từ chiều rộng 320px; danh sách và lịch sử không làm tràn viewport.
- Tương thích cơ chế Angular signals/OnPush đang dùng; polling tiếp tục chạy tối đa một loop dùng chung.

## 11. Test and verification plan

- Mở rộng unit test service/component hiện có để xác minh sắp xếp ổn định, fallback timestamp, A→B response race, generation list/history/poll, poll so với initial load cùng ID, mark-read/send response sau khi đổi hội thoại, polling merge không trùng ID, gửi thành công/thất bại và các thao tác thử lại giữ đúng ID/intent.
- Xác minh template ở trạng thái loading/empty/error, tìm kiếm, chọn/quay lại và compact widget.
- Chạy frontend test suite và build/lint hiện hành trong repository frontend; kiểm tra thủ công trang `/chat` và widget ở viewport rộng, 320px, tablet, gồm thao tác bàn phím và route có `postId`.
- Xác nhận không có thay đổi API/backend và số polling loop không tăng khi trang cùng widget dùng state.

## 12. Open questions and assumptions

- Giả định “bị xáo trộn” chủ yếu là thứ tự hoặc hội thoại/nội dung nhảy do polling và response bất đồng bộ; yêu cầu sửa tận gốc phía frontend trong phạm vi hiện tại, không quy kết hay thay đổi thuật toán backend.
- Giả định giữ giới hạn tải 20 hội thoại/tin nhắn hiện có và tìm kiếm chỉ trên danh sách đã tải; thay đổi pagination cần feature riêng.
- Không có nguồn hiện diện online đáng tin cậy trong contract; giao diện không khẳng định đối tác đang online.

