# Chạy toàn bộ pipeline đánh giá AI: harness Java -> chấm Python -> tổng hợp báo cáo.
#
#   powershell -ExecutionPolicy Bypass -File eval/run_all.ps1
#
# Yêu cầu: rentalhub-be/.env có AI_LLM_BASE_URL / AI_LLM_API_KEY / AI_LLM_MODEL,
# và eval/.venv đã cài -r eval/requirements.txt.

$ErrorActionPreference = "Stop"
$repo = Split-Path -Parent $PSScriptRoot
$python = Join-Path $repo "eval\.venv\Scripts\python.exe"

if (-not (Test-Path $python)) {
    throw "Không tìm thấy $python. Chạy: python -m venv eval/.venv; eval/.venv/Scripts/python.exe -m pip install -r eval/requirements.txt"
}

Write-Host "==> 1/5 Harness AI Room Search (Java + H2 + Groq)" -ForegroundColor Cyan
Push-Location (Join-Path $repo "rentalhub-be")
mvn -q -Dtest=AiSearchEvalIT -DfailIfNoTests=false test
Pop-Location

Write-Host "==> 2/5 Harness AI Chat Planner (Java + Groq)" -ForegroundColor Cyan
Push-Location (Join-Path $repo "rentalhub-be")
mvn -q -Dtest=PlannerEvalIT -DfailIfNoTests=false test
Pop-Location

Write-Host "==> 3/5 Chấm AI Room Search bằng RAGAS" -ForegroundColor Cyan
& $python -X utf8 (Join-Path $repo "eval\ragas_eval.py")

Write-Host "==> 4/5 Chấm AI Chat Planner" -ForegroundColor Cyan
& $python -X utf8 (Join-Path $repo "eval\planner_metrics.py")

Write-Host "==> 5/5 Tổng hợp báo cáo" -ForegroundColor Cyan
& $python -X utf8 (Join-Path $repo "eval\build_report.py")

Write-Host "==> Vẽ ảnh đánh giá" -ForegroundColor Cyan
& $python -X utf8 (Join-Path $repo "eval\make_chart.py")

Write-Host "Xong. Xem eval/REPORT.md và eval/ai_evaluation.png" -ForegroundColor Green
