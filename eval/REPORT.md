# Báo cáo đánh giá chất lượng tính năng AI — RentalHub

> Sinh tự động bởi `eval/build_report.py` từ kết quả harness. Xem `eval/README.md` để biết cách chạy và giới hạn.

## 1. AI Room Search (RAG)

LLM sinh câu trả lời & judge: `openai/gpt-oss-120b` · số ca: **10**

| Metric | Điểm | Ý nghĩa |
|--------|------|---------|
| Faithfulness | 0.7315 | Câu trả lời có bám vào tài liệu truy xuất |
| Context precision | 0.6250 | Tài liệu truy xuất có liên quan câu hỏi |
| Context recall | 0.8333 | Tài liệu truy xuất đủ để trả lời |
| Retrieval precision | 1.0000 | Tỉ lệ phòng trả về đúng ground truth |
| Retrieval recall | 1.0000 | Tỉ lệ phòng đúng được trả về |
| Retrieval F1 | 1.0000 | Cân bằng precision/recall |
| Hit rate | 1.0000 | Có ít nhất một phòng đúng |
| Exact set match | 1.0000 | Tập phòng trả về khớp hoàn toàn |
| LLM answer accepted | 0.0000 | LLM trả lời được kiểm chứng grounding chấp nhận (không rơi về template) |

Độ phủ metric RAGAS: faithfulness 9/10, context precision 8/10, context recall 8/10 (ca thiếu là do giới hạn token/ngày của gói Groq miễn phí trong lúc chấm, không phải lỗi hệ thống).

### Phát hiện chính: bộ kiểm chứng grounding loại bỏ câu trả lời của LLM

- Tỉ lệ câu trả lời LLM được chấp nhận: **0.0** (10/10 ca bị loại). Nghĩa là LLM có sinh câu trả lời, nhưng `ResponseComposer.isGrounded(...)` từ chối và người dùng luôn nhận template tất định.
- Nguyên nhân: bộ kiểm chứng yêu cầu MỌI tên riêng viết hoa và mọi con số/từ chỉ số lượng trong câu LLM phải xuất hiện nguyên văn trong tài liệu. LLM thường thêm từ diễn giải (ví dụ mô tả khu vực) không có trong tài liệu → bị loại. Đây là đánh đổi an toàn (không bịa) nhưng làm mất lợi ích của LLM.

Ví dụ `s01` — "phòng trọ dưới 2 triệu":

- LLM sinh: _Bạn đã có 3 phòng trọ đáp ứng mức giá tối đa 2.000.000đ: phòng 102 (1.200.000đ), phòng 201 (1.500.000đ) và phòng 101 (1.800.000đ). Tất cả đều nằm trong khoảng giá bạn đặt, còn mới đăng và phù hợp với nhu cầu tìm phòng. Để thu hẹp hơn, bạn có thể thêm tiêu chí về diện tích (ví dụ ≥ 20 m²) hoặc tiện í_
- Người dùng nhận (template): _Mình tìm thấy 3 phòng đang trống phù hợp với giá tối đa 2.000.000đ. Gợi ý nổi bật: Phòng trọ giá rẻ cho sinh viên Quy Nhơn, Phòng trọ rộng rãi có chỗ để xe Quy Nhơn, Phòng trọ có máy lạnh gần trung tâm Quy Nhơn._

## 2. AI Chat Planner (intent + trích xuất tiêu chí)

LLM: `openai/gpt-oss-120b` · số ca: **15**

| Metric | Điểm | Ý nghĩa |
|--------|------|---------|
| Intent accuracy | 0.9333 | Phân loại ý định đúng |
| In-scope accuracy | 1.0000 | Quyết định trong/ngoài phạm vi thuê phòng |
| Amenity exact match | 1.0000 | Tập tiện ích trích đúng hoàn toàn |
| Extraction precision | 1.0000 | Giá trị trích ra đúng (phạt cả giá trị bịa) |
| Extraction recall | 1.0000 | Trích đủ giá trị cần |
| Extraction F1 | 1.0000 | Cân bằng precision/recall |

Độ chính xác từng trường:

| Trường | Accuracy |
|--------|----------|
| location | 1.0000 |
| min_price | 1.0000 |
| max_price | 1.0000 |
| min_area | 1.0000 |
| max_area | 1.0000 |
| sort | 1.0000 |

Guard: không phát hiện giá trị bịa (0 extra).

## Giới hạn của phép đánh giá

- Embedding cục bộ `local-hash` phi ngữ nghĩa: chất lượng truy xuất chủ yếu đến từ nhánh keyword + bộ lọc JPA, không phải vector.
- Chạy trên H2 `MODE=MySQL` thay cho MySQL: không tái tạo collation accent-insensitive.
- Chỉ số RAGAS do LLM judge chấm (context precision/recall) có thể dao động và khắt khe với tiếng Việt; nên đọc kèm chỉ số truy xuất tất định (retrieval precision/recall).
- Mẫu nhỏ, LLM judge có thể dao động; rate limit (token/phút và token/ngày) của Groq khiến harness phải retry và một số ca bị chấm thiếu.
