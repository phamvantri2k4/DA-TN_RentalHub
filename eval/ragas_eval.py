"""Đánh giá AI Room Search (RAG) bằng RAGAS + chỉ số truy xuất tất định.

Đọc `eval/ai-search/outputs.json` do harness Java xuất ra, rồi:

1. Chấm 3 metric RAGAS **không cần embedding** (LLM judge = Groq):
   - faithfulness: câu trả lời có bám vào tài liệu truy xuất không.
   - context_precision: tài liệu truy xuất có liên quan tới câu hỏi không (có đối chiếu ground truth).
   - context_recall: tài liệu truy xuất có chứa đủ thông tin cần trả lời không.
2. Tính thêm chỉ số truy xuất tất định so với ground truth nhãn phòng:
   - retrieval_precision / retrieval_recall / retrieval_f1
   - hit_rate (có phòng đúng nào được trả về không)
   - exact_set_match (tập phòng trả về khớp hoàn toàn ground truth)

Kết quả ghi ra `eval/ai-search/ragas_report.json` và in bảng tổng hợp.

LLM judge dùng Groq (OpenAI-compatible). Không dùng metric cần embeddings
(answer_relevancy / answer_correctness) vì Groq không có API embedding.
"""

from __future__ import annotations

import asyncio
import json
import sys
from pathlib import Path
from typing import Any

from openai import OpenAI
from ragas.llms import llm_factory
from ragas.metrics.collections import ContextPrecision, ContextRecall, Faithfulness

REPO_ROOT = Path(__file__).resolve().parent.parent
AI_SEARCH_DIR = REPO_ROOT / "eval" / "ai-search"
ENV_PATH = REPO_ROOT / "rentalhub-be" / ".env"


def load_dotenv() -> dict[str, str]:
    values: dict[str, str] = {}
    if not ENV_PATH.exists():
        return values
    for line in ENV_PATH.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        values[key.strip()] = value.strip().strip('"')
    return values


def build_judge(env: dict[str, str]):
    base_url = env.get("AI_LLM_BASE_URL")
    api_key = env.get("AI_LLM_API_KEY")
    model = env.get("AI_LLM_MODEL")
    if not (base_url and api_key and model):
        raise SystemExit("Thiếu AI_LLM_BASE_URL / AI_LLM_API_KEY / AI_LLM_MODEL trong rentalhub-be/.env")
    client = OpenAI(base_url=base_url, api_key=api_key)
    print(f"[ragas] LLM judge: {model} @ {base_url}")
    # max_tokens mặc định của RAGAS (1024) quá nhỏ cho model reasoning → output bị cắt
    # (IncompleteOutputException). Nâng lên để judge trả về đủ.
    return llm_factory(model, provider="openai", client=client, max_tokens=4096)


def is_transient(error: Exception) -> bool:
    """Lỗi tạm thời (rate limit / mạng) thì nên thử lại; lỗi còn lại nên dừng ngay."""
    name = type(error).__name__.lower()
    text = str(error).lower()
    markers = ("ratelimit", "connection", "timeout", "apistatus", "internalserver", "overloaded")
    return any(marker in name for marker in markers) or any(
        marker in text for marker in ("rate limit", "429", "timed out", "connection", "503", "502")
    )


async def score_with_retry(metric, attempts: int = 4, base_delay: float = 6.0, **kwargs):
    """Chấm một metric; chỉ thử lại với lỗi tạm thời (rate limit / mạng)."""
    for attempt in range(1, attempts + 1):
        try:
            result = await metric.ascore(**kwargs)
            return float(result.value)
        except Exception as error:  # noqa: BLE001 - hiển thị rõ lỗi nhà cung cấp
            if not is_transient(error) or attempt == attempts:
                print(f"    ! bỏ qua metric: {type(error).__name__}: {error}")
                return None
            await asyncio.sleep(base_delay * attempt)
    return None


def retrieval_metrics(expected: list[str], retrieved: list[str]) -> dict[str, Any]:
    expected_set = set(expected)
    retrieved_set = set(retrieved)
    true_positive = len(expected_set & retrieved_set)
    precision = true_positive / len(retrieved_set) if retrieved_set else (1.0 if not expected_set else 0.0)
    recall = true_positive / len(expected_set) if expected_set else 1.0
    f1 = (2 * precision * recall / (precision + recall)) if (precision + recall) > 0 else 0.0
    return {
        "precision": round(precision, 4),
        "recall": round(recall, 4),
        "f1": round(f1, 4),
        "hit": true_positive > 0 or not expected_set,
        "exact_set_match": expected_set == retrieved_set,
        "missing": sorted(expected_set - retrieved_set),
        "extra": sorted(retrieved_set - expected_set),
    }


async def main() -> int:
    outputs_path = AI_SEARCH_DIR / "outputs.json"
    if not outputs_path.exists():
        print(f"Không tìm thấy {outputs_path}. Chạy harness Java trước: mvn -Dtest=AiSearchEvalIT test")
        return 1

    data = json.loads(outputs_path.read_text(encoding="utf-8"))
    cases = data["cases"]
    env = load_dotenv()
    judge = build_judge(env)

    faithfulness = Faithfulness(llm=judge)
    context_precision = ContextPrecision(llm=judge)
    context_recall = ContextRecall(llm=judge)

    records: list[dict[str, Any]] = []
    for case in cases:
        case_id = case["id"]
        question = case["question"]
        answer = case["answer"]
        reference = case["ground_truth"]
        contexts = case.get("contexts") or []

        print(f"[{case_id}] {question} (ctx={len(contexts)})")

        if contexts:
            faith = await score_with_retry(
                faithfulness, user_input=question, response=answer, retrieved_contexts=contexts
            )
            precision = await score_with_retry(
                context_precision, user_input=question, reference=reference, retrieved_contexts=contexts
            )
            recall = await score_with_retry(
                context_recall, user_input=question, reference=reference, retrieved_contexts=contexts
            )
        else:
            # Không có tài liệu truy xuất → các metric ngữ cảnh không xác định (N/A), không phải 0.
            faith = None
            precision = None
            recall = None

        retrieval = retrieval_metrics(case.get("expected_labels", []), case.get("retrieved_labels", []))

        records.append(
            {
                "id": case_id,
                "question": question,
                "answer": answer,
                "llm_answer": case.get("llm_answer"),
                "ground_truth": reference,
                "grounded_by_llm": case.get("llm_answer") is not None and case.get("answer") == case.get("llm_answer"),
                "retrieved_documents": case.get("retrieved_documents"),
                "total_elements": case.get("total_elements"),
                "faithfulness": faith,
                "context_precision": precision,
                "context_recall": recall,
                "retrieval": retrieval,
            }
        )

    def mean(values: list[float | None]) -> float | None:
        present = [value for value in values if value is not None]
        return round(sum(present) / len(present), 4) if present else None

    summary = {
        "cases": len(records),
        "faithfulness": mean([record["faithfulness"] for record in records]),
        "context_precision": mean([record["context_precision"] for record in records]),
        "context_recall": mean([record["context_recall"] for record in records]),
        "faithfulness_scored": sum(1 for record in records if record["faithfulness"] is not None),
        "context_precision_scored": sum(1 for record in records if record["context_precision"] is not None),
        "context_recall_scored": sum(1 for record in records if record["context_recall"] is not None),
        "retrieval_precision": mean([record["retrieval"]["precision"] for record in records]),
        "retrieval_recall": mean([record["retrieval"]["recall"] for record in records]),
        "retrieval_f1": mean([record["retrieval"]["f1"] for record in records]),
        "hit_rate": mean([1.0 if record["retrieval"]["hit"] else 0.0 for record in records]),
        "exact_set_match_rate": mean(
            [1.0 if record["retrieval"]["exact_set_match"] else 0.0 for record in records]
        ),
        "llm_answer_acceptance_rate": mean([1.0 if record["grounded_by_llm"] else 0.0 for record in records]),
    }

    report = {
        "feature": data.get("feature"),
        "model": data.get("model"),
        "generated_at": data.get("generated_at"),
        "judge": env.get("AI_LLM_MODEL"),
        "metrics_note": "3 metric RAGAS không cần embeddings (Groq judge) + chỉ số truy xuất tất định.",
        "summary": summary,
        "cases": records,
    }

    report_path = AI_SEARCH_DIR / "ragas_report.json"
    report_path.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")

    print("\n================ TỔNG HỢP AI ROOM SEARCH (RAG) ================")
    for key, value in summary.items():
        print(f"  {key:32s}: {value}")
    print(f"\nĐã ghi {report_path}")
    return 0


if __name__ == "__main__":
    sys.exit(asyncio.run(main()))
