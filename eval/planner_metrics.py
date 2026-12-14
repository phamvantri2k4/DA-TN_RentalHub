"""Đánh giá AI Chat Planner (intent + trích xuất tiêu chí + chống bịa).

Đọc `eval/planner/outputs.json` do harness Java xuất ra, rồi tính:

- Intent accuracy: phân loại ý định đúng bao nhiêu ca.
- In-scope accuracy: quyết định trong/ngoài phạm vi thuê phòng.
- Trích xuất tiêu chí: micro Precision/Recall/F1 trên tập (trường, giá trị) kỳ vọng,
  cộng độ chính xác từng trường.
- Guard (chống bịa): số giá trị planner điền thêm ngoài ground truth (extra) và bỏ sót (missing).

Kết quả ghi ra `eval/planner/planner_report.json` và in bảng tổng hợp.
"""

from __future__ import annotations

import json
import sys
import unicodedata
from pathlib import Path
from typing import Any

REPO_ROOT = Path(__file__).resolve().parent.parent
PLANNER_DIR = REPO_ROOT / "eval" / "planner"

SCALAR_FIELDS = ["location", "min_price", "max_price", "min_area", "max_area", "sort"]
# Location so khớp mờ (chứa nhau) nên tách khỏi micro-F1; đo riêng bằng field_accuracy.
ITEM_FIELDS = ["min_price", "max_price", "min_area", "max_area", "sort"]


def strip_diacritics(value: str) -> str:
    decomposed = unicodedata.normalize("NFD", value)
    without_marks = "".join(ch for ch in decomposed if unicodedata.category(ch) != "Mn")
    return without_marks.replace("đ", "d").replace("Đ", "D")


def normalize_text(value: Any) -> str | None:
    if value is None:
        return None
    text = strip_diacritics(str(value)).lower().strip()
    return " ".join(text.split()) if text else None


def normalize_number(value: Any) -> float | None:
    if value is None:
        return None
    try:
        return float(value)
    except (TypeError, ValueError):
        return None


def location_matches(expected: Any, actual: Any) -> bool:
    expected_norm = normalize_text(expected)
    actual_norm = normalize_text(actual)
    if expected_norm is None:
        return actual_norm is None
    if actual_norm is None:
        return False
    # Kỳ vọng là địa danh cốt lõi; chấp nhận khi kỳ vọng nằm trong địa danh chi tiết hơn
    # (ví dụ: "Quy Nhơn" khớp "Đại học Quy Nhơn").
    return expected_norm in actual_norm or actual_norm in expected_norm


def scalar_items(prefix: str, case_id: str, snapshot: dict[str, Any]) -> set[tuple[str, str, str]]:
    items: set[tuple[str, str, str]] = set()
    for field in ITEM_FIELDS:
        value = snapshot.get(field)
        if field == "sort":
            normalized = normalize_text(value)
        else:
            normalized = normalize_number(value)
        if normalized is None:
            continue
        items.add((case_id, field, str(normalized)))
    return items


def amenity_items(case_id: str, amenities: list[str] | None) -> set[tuple[str, str, str]]:
    items: set[tuple[str, str, str]] = set()
    for code in amenities or []:
        normalized = normalize_text(code)
        if normalized:
            items.add((case_id, "amenity", normalized))
    return items


def field_accuracy(records: list[dict[str, Any]], field: str) -> float:
    correct = 0
    for record in records:
        expected = record["expected"]
        actual = record["actual"]
        if field == "location":
            correct += 1 if location_matches(expected.get(field), actual.get(field)) else 0
        elif field == "sort":
            correct += 1 if normalize_text(expected.get(field)) == normalize_text(actual.get(field)) else 0
        else:
            correct += 1 if normalize_number(expected.get(field)) == normalize_number(actual.get(field)) else 0
    return round(correct / len(records), 4) if records else 0.0


def main() -> int:
    outputs_path = PLANNER_DIR / "outputs.json"
    if not outputs_path.exists():
        print(f"Không tìm thấy {outputs_path}. Chạy harness Java trước: mvn -Dtest=PlannerEvalIT test")
        return 1

    data = json.loads(outputs_path.read_text(encoding="utf-8"))
    cases = data["cases"]

    # Ground truth lấy từ dataset.json (nguồn sự thật), để chỉnh kỳ vọng không cần chạy lại Java.
    dataset_path = PLANNER_DIR / "dataset.json"
    expected_by_id: dict[str, dict[str, Any]] = {}
    if dataset_path.exists():
        dataset = json.loads(dataset_path.read_text(encoding="utf-8"))
        expected_by_id = {case["id"]: case["expected"] for case in dataset["cases"]}

    expected_items: set[tuple[str, str, str]] = set()
    actual_items: set[tuple[str, str, str]] = set()
    intent_correct = 0
    scope_correct = 0
    amenity_correct = 0
    records: list[dict[str, Any]] = []

    for case in cases:
        case_id = case["id"]
        expected = expected_by_id.get(case_id, case["expected"])
        actual = case["actual"]

        expected_items |= scalar_items("expected", case_id, expected)
        actual_items |= scalar_items("actual", case_id, actual)
        expected_items |= amenity_items(case_id, expected.get("amenities"))
        actual_items |= amenity_items(case_id, actual.get("amenities"))

        intent_ok = normalize_text(expected.get("intent")) == normalize_text(actual.get("intent"))
        scope_ok = bool(expected.get("in_scope")) == bool(actual.get("in_scope"))
        amenity_ok = set(normalize_text(code) for code in expected.get("amenities") or []) == set(
            normalize_text(code) for code in actual.get("amenities") or []
        )
        intent_correct += 1 if intent_ok else 0
        scope_correct += 1 if scope_ok else 0
        amenity_correct += 1 if amenity_ok else 0

        records.append(
            {
                "id": case_id,
                "message": case["message"],
                "expected_intent": expected.get("intent"),
                "actual_intent": actual.get("intent"),
                "intent_ok": intent_ok,
                "scope_ok": scope_ok,
                "amenities_ok": amenity_ok,
                "location_ok": location_matches(expected.get("location"), actual.get("location")),
                "expected": expected,
                "actual": actual,
            }
        )

        status = "OK " if intent_ok and scope_ok else "MISS"
        print(
            f"[{status}] {case_id} | intent {actual.get('intent')} (exp {expected.get('intent')}) "
            f"| loc={actual.get('location')} | maxP={actual.get('max_price')} | amen={actual.get('amenities')}"
        )

    true_positive = len(expected_items & actual_items)
    precision = true_positive / len(actual_items) if actual_items else 0.0
    recall = true_positive / len(expected_items) if expected_items else 0.0
    f1 = (2 * precision * recall / (precision + recall)) if (precision + recall) > 0 else 0.0

    missing = sorted(expected_items - actual_items)
    extra = sorted(actual_items - expected_items)

    summary = {
        "cases": len(records),
        "intent_accuracy": round(intent_correct / len(records), 4) if records else 0.0,
        "in_scope_accuracy": round(scope_correct / len(records), 4) if records else 0.0,
        "amenity_exact_match_rate": round(amenity_correct / len(records), 4) if records else 0.0,
        "extraction_precision": round(precision, 4),
        "extraction_recall": round(recall, 4),
        "extraction_f1": round(f1, 4),
        "field_accuracy": {field: field_accuracy(records, field) for field in SCALAR_FIELDS},
        "guard_missing_values": [f"{case_id}:{field}={value}" for case_id, field, value in missing],
        "guard_extra_values": [f"{case_id}:{field}={value}" for case_id, field, value in extra],
    }

    report = {
        "feature": data.get("feature"),
        "model": data.get("model"),
        "generated_at": data.get("generated_at"),
        "summary": summary,
        "cases": records,
    }

    report_path = PLANNER_DIR / "planner_report.json"
    report_path.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")

    print("\n================ TỔNG HỢP AI CHAT PLANNER ================")
    print(f"  intent_accuracy            : {summary['intent_accuracy']}")
    print(f"  in_scope_accuracy          : {summary['in_scope_accuracy']}")
    print(f"  amenity_exact_match_rate   : {summary['amenity_exact_match_rate']}")
    print(f"  extraction_precision       : {summary['extraction_precision']}")
    print(f"  extraction_recall          : {summary['extraction_recall']}")
    print(f"  extraction_f1              : {summary['extraction_f1']}")
    print(f"  field_accuracy             : {summary['field_accuracy']}")
    print(f"  guard_extra_values (bịa)   : {summary['guard_extra_values']}")
    print(f"\nĐã ghi {report_path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
