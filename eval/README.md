# Đánh giá chất lượng 2 tính năng AI của RentalHub

Bộ harness đánh giá thật (không mock kết quả) cho hai tính năng AI:

| # | Tính năng | Cách đánh giá | Thư mục |
|---|-----------|---------------|---------|
| 1 | **AI Room Search** (`POST /api/ai/room-search`, RAG) | RAGAS (faithfulness, context precision/recall, không cần embeddings) + chỉ số truy xuất tất định | `eval/ai-search/` |
| 2 | **AI Chat Planner** (`AiChatPlanner`: intent + trích xuất tiêu chí) | Harness metric riêng: intent accuracy, in-scope accuracy, extraction P/R/F1, guard chống bịa | `eval/planner/` |

Nguyên tắc: dùng **LLM Groq thật** (`openai/gpt-oss-120b`) cho cả sinh câu trả lời lẫn LLM judge;
seed **corpus có kiểm soát** để biết chắc đáp án đúng (ground truth gán tay).

## Kiến trúc

```
eval/
├── ai-search/
│   ├── dataset.json        # corpus phòng + câu hỏi + ground_truth + nhãn phòng kỳ vọng
│   ├── outputs.json        # HARNESS JAVA xuất: question/answer/contexts/ground_truth/labels
│   ├── ragas_report.json   # PYTHON xuất: điểm RAGAS + chỉ số truy xuất
│   └── ...
├── planner/
│   ├── dataset.json        # tin nhắn + tiêu chí trước + intent/tiêu chí kỳ vọng
│   ├── outputs.json        # HARNESS JAVA xuất: intent + tiêu chí thực tế
│   └── planner_report.json # PYTHON xuất: intent accuracy + extraction F1 + guard
├── ragas_eval.py           # chấm AI Search bằng RAGAS (Groq judge)
├── planner_metrics.py      # chấm AI Chat Planner
├── build_report.py         # tổng hợp báo cáo Markdown
├── make_chart.py           # vẽ ảnh dashboard từ kết quả
├── ai_evaluation.png       # ảnh dashboard tổng hợp 2 tính năng
├── ai_search_metrics.png   # ảnh riêng AI Room Search
├── planner_metrics.png     # ảnh riêng AI Chat Planner
├── requirements.txt
└── README.md
```

Lớp harness Java nằm ở `rentalhub-be/src/test/java/rentalhub_be/eval/`:

- `EvalSupport.java` — đọc `.env`, dựng LLM Groq thật, bọc retry (chống rate limit), thêm default
  timestamp cho H2, bắt prompt để tái dựng ngữ cảnh RAG.
- `AiSearchEvalIT.java` — `@DataJpaTest` trên H2 (MODE=MySQL): seed corpus, chạy `AiRoomSearchService`
  thật (JPA Specification lọc cứng giá/diện tích/tiện ích/địa danh), gọi LLM Groq sinh câu trả lời.
- `PlannerEvalIT.java` — gọi `AiChatPlanner.plan` thật với LLM Groq (không cần DB).

## Cách chạy

### 1. Cài Python (một lần)

```powershell
python -m venv eval/.venv
eval/.venv/Scripts/python.exe -m pip install -r eval/requirements.txt
```

### 2. Xuất dữ liệu bằng harness Java (cần `rentalhub-be/.env` có `AI_LLM_API_KEY`)

```powershell
cd rentalhub-be
mvn -q -Dtest=AiSearchEvalIT -DfailIfNoTests=false test
mvn -q -Dtest=PlannerEvalIT   -DfailIfNoTests=false test
```

Mỗi harness ghi `eval/<tên>/outputs.json`.

### 3. Chấm điểm bằng Python

```powershell
eval/.venv/Scripts/python.exe -X utf8 eval/ragas_eval.py
eval/.venv/Scripts/python.exe -X utf8 eval/planner_metrics.py
```

### 4. Tổng hợp báo cáo và ảnh

```powershell
eval/.venv/Scripts/python.exe -X utf8 eval/build_report.py
eval/.venv/Scripts/python.exe -X utf8 eval/make_chart.py
```

Kết quả: `eval/REPORT.md` (báo cáo) và `eval/ai_evaluation.png`, `eval/ai_search_metrics.png`,
`eval/planner_metrics.png` (ảnh biểu đồ từ số liệu thật).

## Vì sao chọn các metric này

- **Chỉ dùng metric RAGAS không cần embeddings.** Groq không cung cấp API embedding, mà
  `answer_relevancy` / `answer_correctness` cần embeddings. `faithfulness`, `context_precision`,
  `context_recall` chỉ cần LLM judge → chạy được với Groq.
- **Chạy pipeline thật trên H2 (MODE=MySQL).** Bộ lọc cứng của AI Search là JPA Specification chạy
  trong DB; mock repository sẽ bỏ qua chúng nên kết quả vô nghĩa. H2 dựng schema từ toàn bộ entity.
- **Corpus nhỏ, kiểm soát.** Mỗi câu hỏi có `ground_truth` và tập nhãn phòng đúng để tính cả metric
  định tính (RAGAS) lẫn định lượng (precision/recall truy xuất).

## Giới hạn đã biết (ghi rõ để không hiểu sai kết quả)

1. **Embedding cục bộ yếu.** `.env` không cấu hình `AI_EMBEDDING_*` nên hệ thống dùng
   `local-hash` (băm từ khoá, phi ngữ nghĩa). Truy xuất vector không phản ánh chất lượng embedding
   thật; chất lượng đến từ nhánh keyword + bộ lọc JPA. Đây là giới hạn của môi trường đánh giá,
   không phải của thiết kế.
2. **H2 thay MySQL.** H2 `MODE=MySQL` không tái tạo collation accent-insensitive và `MEDIUMTEXT`
   của MySQL, nên corpus lưu địa chỉ không dấu. Kết quả lọc địa danh vì thế không đại diện 100% cho
   MySQL.
3. **Rate limit Groq.** Gói miễn phí giới hạn TPM nên harness tự thử lại (retry/backoff); thời gian
   chạy dài hơn và có thể vẫn rơi về fallback tất định nếu cạn hạn mức.
4. **Kích thước mẫu nhỏ** (10 + 15 ca) — đủ để phát hiện lỗi hệ thống, không đủ để suy rộng thống kê.
