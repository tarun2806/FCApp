/**
 * Collapse legacy duplicate saved-address rows for display. The backend now
 * prevents new duplicates; this is a defensive filter for rows created before
 * dedupe existed. First occurrence wins (list is default-first, oldest-first).
 */
export function dedupeAddresses(list) {
  const seen = new Set();
  return (list || []).filter((a) => {
    const key = [a.line1, a.line2, a.area, a.city, a.pincode]
      .map((s) => (s || '').trim().toLowerCase().replace(/\s+/g, ' '))
      .join('|');
    if (seen.has(key)) return false;
    seen.add(key);
    return true;
  });
}
