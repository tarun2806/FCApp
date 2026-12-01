const KEY = 'f2c.pendingPayment';

export function savePendingPayment(orderNumber, payment) {
  try {
    sessionStorage.setItem(KEY, JSON.stringify({ orderNumber, ...payment }));
  } catch {
    return;
  }
}

export function loadPendingPayment(orderNumber) {
  try {
    const stored = JSON.parse(sessionStorage.getItem(KEY) || 'null');
    if (orderNumber && stored?.orderNumber && stored.orderNumber !== orderNumber) return null;
    return stored;
  } catch {
    return null;
  }
}

export function clearPendingPayment() {
  try {
    sessionStorage.removeItem(KEY);
  } catch {
    return;
  }
}
