/** Parses a positive integer route parameter, returning null for invalid values. */
export function parsePositiveId(value: string | null): number | null {
  if (!value || !/^[1-9]\d*$/.test(value)) return null;

  const parsed = Number(value);
  return Number.isSafeInteger(parsed) ? parsed : null;
}
