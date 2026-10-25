import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { createDebouncedSearch, LIVE_SEARCH_DEBOUNCE_MS } from './live-search';

describe('createDebouncedSearch', () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('reports a pending search and flushes it immediately', () => {
    const action = vi.fn();
    const search = createDebouncedSearch(action);

    search.schedule();
    expect(search.isPending()).toBe(true);

    search.flush();
    expect(action).toHaveBeenCalledTimes(1);
    expect(search.isPending()).toBe(false);

    vi.advanceTimersByTime(LIVE_SEARCH_DEBOUNCE_MS + 10);
    expect(action).toHaveBeenCalledTimes(1);
  });

  it('cancels a pending search without running it', () => {
    const action = vi.fn();
    const search = createDebouncedSearch(action);

    search.schedule();
    search.cancel();

    expect(search.isPending()).toBe(false);
    vi.advanceTimersByTime(LIVE_SEARCH_DEBOUNCE_MS + 10);
    expect(action).not.toHaveBeenCalled();
  });

  it('does nothing when flushing without a pending search', () => {
    const action = vi.fn();
    const search = createDebouncedSearch(action);

    search.flush();

    expect(action).not.toHaveBeenCalled();
  });
});
