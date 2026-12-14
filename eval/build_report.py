"""Tổng hợp báo cáo Markdown từ kết quả 2 harness.

Đọc `eval/ai-search/ragas_report.json` và `eval/planner/planner_report.json`, ghi ra
`eval/REPORT.md` — bảng metric, vài quan sát tự động, và phần ví dụ ca lỗi.
"""

from __future__ import annotations

import json
from pathlib import Path
from typing import Any

REPO_ROOT = Path(__file__).resolve().parent.parent
AI_SEARCH_REPORT = REPO_ROOT / "eval" / "ai-search" / "ragas_report.json"
PLANNER_REPORT = REPO_ROOT / "eval" / "planner" / "planner_report.json"
OUTPUT = REPO_ROOT / "eval" / "REPORT.md"


def load(path: Path) -> dict[str, Any] | None:
    if not path.exists():
        return None
    return json.loads(path.read_text(encoding="utf-8"))


def fmt(value: Any) -> str:
    if value is None:
        return "—"
    if isinstance(value, float):
        return f"{value:.4f}"
    return str(value)


def ai_search_section(report: dict[str, Any]) -> str:
    summary = report["summary"]
    lines = [
        "## 1. AI Room Search (RAG)",
        "",
        f"LLM sinh câu trả lời & judge: `{report.get('model')}` · số ca: **{summary['cases']}**",
        "",
        "| Metric | Điểm | Ý nghĩa |",
        "|--------|------|---------|",
        f"| Faithfulness | {fmt(summary['faithfulness'])} | Câu trả lời có bám vào tài liệu truy xuất |",
        f"| Context precision | {fmt(summary['context_precision'])} | Tài liệu truy xuất có liên quan câu hỏi |",
        f"| Context recall | {fmt(summary['context_recall'])} | Tài liệu truy xuất đủ để trả lời |",
        f"| Retrieval precision | {fmt(summary['retrieval_precision'])} | Tỉ lệ phòng trả về đúng ground truth |",
        f"| Retrieval recall | {fmt(summary['retrieval_recall'])} | Tỉ lệ phòng đúng được trả về |",
        f"| Retrieval F1 | {fmt(summary['retrieval_f1'])} | Cân bằng precision/recall |",
        f"| Hit rate | {fmt(summary['hit_rate'])} | Có ít nhất một phòng đúng |",
        f"| Exact set match | {fmt(summary['exact_set_match_rate'])} | Tập phòng trả về khớp hoàn toàn |",
        f"| LLM answer accepted | {fmt(summary['llm_answer_acceptance_rate'])} | LLM trả lời được kiểm chứng grounding chấp nhận (không rơi về template) |",
        "",
    ]

    scored = (
        f"Độ phủ metric RAGAS: faithfulness {summary.get('faithfulness_scored', summary['cases'])}/{summary['cases']}, "
        f"context precision {summary.get('context_precision_scored', summary['cases'])}/{summary['cases']}, "
        f"context recall {summary.get('context_recall_scored', summary['cases'])}/{summary['cases']} "
        "(ca thiếu là do giới hạn token/ngày của gói Groq miễn phí trong lúc chấm, không phải lỗi hệ thống)."
    )
    lines.append(scored)
    lines.append("")

    misses = [case for case in report["cases"] if not case["retrieval"]["exact_set_match"]]
    if misses:
        lines.append("**Ca truy xuất chưa khớp hoàn toàn:**")
        lines.append("")
        for case in misses:
            retrieval = case["retrieval"]
            lines.append(
                f"- `{case['id']}` \"{case['question']}\" — thiếu {retrieval['missing']}, thừa {retrieval['extra']}"
            )
        lines.append("")

    acceptance = summary["llm_answer_acceptance_rate"]
    if acceptance is not None and acceptance < 1.0:
        rejected = [case for case in report["cases"] if not case["grounded_by_llm"]]
        lines.append("### Phát hiện chính: bộ kiểm chứng grounding loại bỏ câu trả lời của LLM")
        lines.append("")
        lines.append(
            f"- Tỉ lệ câu trả lời LLM được chấp nhận: **{acceptance}** ({len(rejected)}/{summary['cases']} ca bị loại). "
            "Nghĩa là LLM có sinh câu trả lời, nhưng `ResponseComposer.isGrounded(...)` từ chối và người dùng "
            "luôn nhận template tất định."
        )
        lines.append(
            "- Nguyên nhân: bộ kiểm chứng yêu cầu MỌI tên riêng viết hoa và mọi con số/từ chỉ số lượng trong câu "
            "LLM phải xuất hiện nguyên văn trong tài liệu. LLM thường thêm từ diễn giải (ví dụ mô tả khu vực) "
            "không có trong tài liệu → bị loại. Đây là đánh đổi an toàn (không bịa) nhưng làm mất lợi ích của LLM."
        )
        example = rejected[0]
        lines.append("")
        lines.append(f"Ví dụ `{example['id']}` — \"{example['question']}\":")
        lines.append("")
        lines.append(f"- LLM sinh: _{str(example.get('llm_answer'))[:300]}_")
        lines.append(f"- Người dùng nhận (template): _{str(example['answer'])[:300]}_")
        lines.append("")
    return "\n".join(lines)


def planner_section(report: dict[str, Any]) -> str:
    summary = report["summary"]
    lines = [
        "## 2. AI Chat Planner (intent + trích xuất tiêu chí)",
        "",
        f"LLM: `{report.get('model')}` · số ca: **{summary['cases']}**",
        "",
        "| Metric | Điểm | Ý nghĩa |",
        "|--------|------|---------|",
        f"| Intent accuracy | {fmt(summary['intent_accuracy'])} | Phân loại ý định đúng |",
        f"| In-scope accuracy | {fmt(summary['in_scope_accuracy'])} | Quyết định trong/ngoài phạm vi thuê phòng |",
        f"| Amenity exact match | {fmt(summary['amenity_exact_match_rate'])} | Tập tiện ích trích đúng hoàn toàn |",
        f"| Extraction precision | {fmt(summary['extraction_precision'])} | Giá trị trích ra đúng (phạt cả giá trị bịa) |",
        f"| Extraction recall | {fmt(summary['extraction_recall'])} | Trích đủ giá trị cần |",
        f"| Extraction F1 | {fmt(summary['extraction_f1'])} | Cân bằng precision/recall |",
        "",
        "Độ chính xác từng trường:",
        "",
        "| Trường | Accuracy |",
        "|--------|----------|",
    ]
    for field, value in summary["field_accuracy"].items():
        lines.append(f"| {field} | {fmt(value)} |")
    lines.append("")

    if summary["guard_extra_values"]:
        lines.append("**Guard phát hiện giá trị bịa (có nhưng ground truth không có):**")
        lines.append("")
        for item in summary["guard_extra_values"]:
            lines.append(f"- `{item}`")
        lines.append("")
    else:
        lines.append("Guard: không phát hiện giá trị bịa (0 extra).")
        lines.append("")

    if summary["guard_missing_values"]:
        lines.append("**Giá trị bị bỏ sót:**")
        lines.append("")
        for item in summary["guard_missing_values"]:
            lines.append(f"- `{item}`")
        lines.append("")
    return "\n".join(lines)


def main() -> int:
    ai_search = load(AI_SEARCH_REPORT)
    planner = load(PLANNER_REPORT)
    if ai_search is None and planner is None:
        print("Chưa có report nào. Chạy harness Java + script Python trước.")
        return 1

    parts = [
        "# Báo cáo đánh giá chất lượng tính năng AI — RentalHub",
        "",
        "> Sinh tự động bởi `eval/build_report.py` từ kết quả harness. Xem `eval/README.md` để biết cách chạy và giới hạn.",
        "",
    ]
    if ai_search is not None:
        parts.append(ai_search_section(ai_search))
    if planner is not None:
        parts.append(planner_section(planner))

    parts.append("## Giới hạn của phép đánh giá")
    parts.append("")
    parts.append("- Embedding cục bộ `local-hash` phi ngữ nghĩa: chất lượng truy xuất chủ yếu đến từ nhánh keyword + bộ lọc JPA, không phải vector.")
    parts.append("- Chạy trên H2 `MODE=MySQL` thay cho MySQL: không tái tạo collation accent-insensitive.")
    parts.append("- Chỉ số RAGAS do LLM judge chấm (context precision/recall) có thể dao động và khắt khe với tiếng Việt; nên đọc kèm chỉ số truy xuất tất định (retrieval precision/recall).")
    parts.append("- Mẫu nhỏ, LLM judge có thể dao động; rate limit (token/phút và token/ngày) của Groq khiến harness phải retry và một số ca bị chấm thiếu.")
    parts.append("")

    OUTPUT.write_text("\n".join(parts), encoding="utf-8")
    print(f"Đã ghi {OUTPUT}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
