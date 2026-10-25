/** Thời gian chờ sau lần nhập cuối trước khi chạy tìm kiếm realtime. */
export const LIVE_SEARCH_DEBOUNCE_MS = 350;

export interface DebouncedSearch {
  schedule(): void;
  cancel(): void;
  isPending(): boolean;
  /** Chạy ngay lần tìm kiếm đang chờ (nếu có) và huỷ timer. */
  flush(): void;
}

/**
 * Gộp các lần gọi liên tiếp thành một lần chạy sau `delayMs`.
 * Dùng cho ô tìm kiếm realtime để người dùng không phải bấm nút tìm.
 */
export function createDebouncedSearch(
  action: () => void,
  delayMs = LIVE_SEARCH_DEBOUNCE_MS
): DebouncedSearch {
  let timer: ReturnType<typeof setTimeout> | null = null;

  function cancel(): void {
    if (timer === null) return;
    clearTimeout(timer);
    timer = null;
  }

  function isPending(): boolean {
    return timer !== null;
  }

  function flush(): void {
    if (timer === null) return;
    cancel();
    action();
  }

  return {
    schedule(): void {
      cancel();
      timer = setTimeout(() => {
        timer = null;
        action();
      }, delayMs);
    },
    cancel,
    isPending,
    flush
  };
}
