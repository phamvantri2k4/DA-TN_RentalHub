"""Vẽ ảnh đánh giá AI từ kết quả harness thật (không bịa số).

Đọc `eval/ai-search/ragas_report.json` + `eval/planner/planner_report.json`, xuất:

- eval/ai_evaluation.png     — dashboard tổng hợp 2 tính năng
- eval/ai_search_metrics.png — biểu đồ riêng AI Room Search
- eval/planner_metrics.png   — biểu đồ riêng AI Chat Planner
"""

from __future__ import annotations

import json
from pathlib import Path
from typing import Any

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
AI_REPORT = ROOT / "eval" / "ai-search" / "ragas_report.json"
PL_REPORT = ROOT / "eval" / "planner" / "planner_report.json"

plt.rcParams["font.family"] = "DejaVu Sans"
plt.rcParams["axes.edgecolor"] = "#cbd5e1"

INK = "#0f172a"
MUTED = "#64748b"
AI_BLUE = "#2563eb"
AI_TEAL = "#0d9488"
PL_PURPLE = "#7c3aed"
PL_ORANGE = "#ea580c"
GRID = "#e2e8f0"


def load(path: Path) -> dict[str, Any] | None:
    return json.loads(path.read_text(encoding="utf-8")) if path.exists() else None


def bar_panel(ax, labels, values, colors, title, subtitle=None, xmax=1.08) -> None:
    safe = [0.0 if v is None else float(v) for v in values]
    draw = [max(value, 0.006) for value in safe]
    bars = ax.bar(range(len(draw)), draw, color=colors, width=0.6, zorder=3)
    ax.set_xticks(range(len(labels)))
    ax.set_xticklabels(labels, fontsize=9, color=INK)
    ax.set_ylim(0, xmax)
    ax.set_yticks([0, 0.25, 0.5, 0.75, 1.0])
    ax.set_yticklabels(["0", "0.25", "0.5", "0.75", "1.0"], fontsize=8, color=MUTED)
    ax.set_title(title, fontsize=13, fontweight="bold", loc="left", color=INK, pad=28)
    if subtitle:
        ax.text(0, 1.015, subtitle, transform=ax.transAxes, fontsize=8.5, color=MUTED)
    ax.grid(axis="y", color=GRID, zorder=0)
    ax.spines[["top", "right"]].set_visible(False)
    ax.tick_params(axis="x", length=0)
    for bar, value in zip(bars, values):
        label = "N/A" if value is None else f"{value:.3f}"
        ax.text(bar.get_x() + bar.get_width() / 2, bar.get_height() + 0.025, label,
                ha="center", va="bottom", fontsize=9.5, fontweight="bold",
                color=(MUTED if value is None else INK))


def header(fig, ai, planner) -> None:
    fig.text(0.055, 0.955, "Đánh giá chất lượng 2 tính năng AI — RentalHub",
             fontsize=22, fontweight="bold", color=INK)
    model = (ai or {}).get("model") or (planner or {}).get("model") or "n/a"
    ai_cases = ai["summary"]["cases"] if ai else 0
    pl_cases = planner["summary"]["cases"] if planner else 0
    fig.text(0.055, 0.918,
             f"LLM & judge: {model}   ·   AI Room Search: {ai_cases} ca (RAG)   ·   "
             f"AI Chat Planner: {pl_cases} ca   ·   Harness thật, không mock",
             fontsize=10.5, color=MUTED)


def build_dashboard(ai, planner) -> Path:
    fig = plt.figure(figsize=(16, 9), dpi=140)
    fig.patch.set_facecolor("white")
    header(fig, ai, planner)
    gs = fig.add_gridspec(2, 2, left=0.06, right=0.97, top=0.79, bottom=0.10,
                          hspace=0.52, wspace=0.22)

    if ai:
        s = ai["summary"]
        ax = fig.add_subplot(gs[0, 0])
        bar_panel(
            ax,
            ["Faithfulness", "Context\nprecision", "Context\nrecall"],
            [s.get("faithfulness"), s.get("context_precision"), s.get("context_recall")],
            [AI_BLUE, AI_BLUE, AI_BLUE],
            "AI Room Search — 3 metric RAGAS (LLM judge)",
            subtitle="Không cần embeddings (Groq không có API embedding)",
        )
        ax = fig.add_subplot(gs[0, 1])
        bar_panel(
            ax,
            ["Retrieval\nprecision", "Retrieval\nrecall", "Retrieval\nF1", "Hit\nrate",
             "Exact set\nmatch", "LLM answer\naccepted"],
            [s.get("retrieval_precision"), s.get("retrieval_recall"), s.get("retrieval_f1"),
             s.get("hit_rate"), s.get("exact_set_match_rate"),
             s.get("llm_answer_acceptance_rate")],
            [AI_TEAL, AI_TEAL, AI_TEAL, AI_TEAL, AI_TEAL, "#dc2626"],
            "AI Room Search — truy xuất tất định & grounding",
            subtitle="Đỏ = câu trả lời LLM bị bộ kiểm chứng loại, rơi về template",
        )

    if planner:
        s = planner["summary"]
        ax = fig.add_subplot(gs[1, 0])
        bar_panel(
            ax,
            ["Intent\naccuracy", "In-scope\naccuracy", "Amenity\nexact match",
             "Extraction\nprecision", "Extraction\nrecall", "Extraction\nF1"],
            [s.get("intent_accuracy"), s.get("in_scope_accuracy"),
             s.get("amenity_exact_match_rate"), s.get("extraction_precision"),
             s.get("extraction_recall"), s.get("extraction_f1")],
            [PL_PURPLE] * 6,
            "AI Chat Planner — intent & trích xuất tiêu chí",
            subtitle="Micro P/R/F1 trên tập (trường, giá trị); guard chống bịa",
        )
        ax = fig.add_subplot(gs[1, 1])
        fields = s.get("field_accuracy", {})
        keys = ["location", "min_price", "max_price", "min_area", "max_area", "sort"]
        bar_panel(
            ax,
            ["location", "min_price", "max_price", "min_area", "max_area", "sort"],
            [fields.get(key) for key in keys],
            [PL_ORANGE] * len(keys),
            "AI Chat Planner — độ chính xác từng trường",
            subtitle="Kỳ vọng gán tay theo hợp đồng của planner",
        )

    fig.text(0.055, 0.035,
             "Nguồn: eval/ai-search/ragas_report.json · eval/planner/planner_report.json. "
             "Giới hạn: embedding local-hash, H2 thay MySQL, mẫu nhỏ; vài ca RAGAS thiếu do giới hạn token/ngày của Groq.",
             fontsize=8.5, color=MUTED)

    path = ROOT / "eval" / "ai_evaluation.png"
    fig.savefig(path, facecolor="white")
    plt.close(fig)
    return path


def build_single(summary: dict[str, Any], title: str, labels, keys, colors, name: str) -> Path:
    fig = plt.figure(figsize=(12, 6.2), dpi=140)
    fig.patch.set_facecolor("white")
    ax = fig.add_axes([0.08, 0.16, 0.88, 0.7])
    bar_panel(ax, labels, [summary.get(key) for key in keys], colors, title)
    fig.text(0.08, 0.045, "Nguồn: harness Java + RAGAS (Groq judge) — số liệu thật, không mock.",
             fontsize=9, color=MUTED)
    path = ROOT / "eval" / name
    fig.savefig(path, facecolor="white")
    plt.close(fig)
    return path


def main() -> int:
    ai = load(AI_REPORT)
    planner = load(PL_REPORT)
    if ai is None and planner is None:
        print("Chưa có report. Chạy harness trước.")
        return 1

    dashboard = build_dashboard(ai, planner)
    print(f"Đã ghi {dashboard}")

    if ai:
        path = build_single(
            ai["summary"],
            "AI Room Search (RAG) — điểm đánh giá",
            ["Faithfulness", "Context\nprecision", "Context\nrecall",
             "Retrieval\nF1", "Hit rate", "Exact match"],
            ["faithfulness", "context_precision", "context_recall",
             "retrieval_f1", "hit_rate", "exact_set_match_rate"],
            [AI_BLUE, AI_BLUE, AI_BLUE, AI_TEAL, AI_TEAL, AI_TEAL],
            "ai_search_metrics.png",
        )
        print(f"Đã ghi {path}")

    if planner:
        s = planner["summary"]
        path = build_single(
            s,
            "AI Chat Planner — điểm đánh giá",
            ["Intent\naccuracy", "In-scope\naccuracy", "Amenity\nexact",
             "Extraction\nprecision", "Extraction\nrecall", "Extraction\nF1"],
            ["intent_accuracy", "in_scope_accuracy", "amenity_exact_match_rate",
             "extraction_precision", "extraction_recall", "extraction_f1"],
            [PL_PURPLE] * 6,
            "planner_metrics.png",
        )
        print(f"Đã ghi {path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())