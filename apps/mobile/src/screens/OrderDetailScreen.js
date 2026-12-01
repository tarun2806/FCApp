import React, { useCallback, useEffect, useState } from 'react';
import { Alert, ScrollView, StyleSheet, Text, View } from 'react-native';
import { useRoute } from '@react-navigation/native';

import { api } from '../lib/api';
import { useAuth } from '../lib/auth';
import { isRazorpayAvailable, openRazorpayCheckout } from '../lib/razorpay';
import { COLORS, formatDateTime, money, ORDER_STATUS_LABELS, STATUS_STEPS, qty } from '../lib/format';
import { Badge, Card, ErrorState, ListSkeleton, Muted, PrimaryButton, SecondaryButton } from '../components/ui';

const CANCELABLE = new Set(['PLACED', 'CONFIRMED', 'PREPARING']);

export default function OrderDetailScreen() {
  const route = useRoute();
  const { orderNumber } = route.params || {};
  const { isAuthed, ready, user } = useAuth();
  const [order, setOrder] = useState(null);
  const [resumePayment, setResumePayment] = useState(null);
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);
  const [paying, setPaying] = useState(false);

  const load = useCallback(() => {
    setError(null); setResumePayment(null);
    api(`/orders/${orderNumber}`)
      .then(async (o) => {
        setOrder(o);
        if (o.paymentMethod === 'ONLINE') {
          try { setResumePayment(await api(`/orders/${orderNumber}/payment`)); }
          catch { setResumePayment(null); }
        }
      })
      .catch((e) => setError(e));
  }, [orderNumber]);
  useEffect(() => { if (ready && isAuthed) load(); }, [ready, isAuthed, load]);

  const act = async (path, body, okMsg) => {
    setBusy(true);
    try {
      const res = await api(path, { method: 'POST', body });
      if (okMsg) Alert.alert('Done', okMsg);
      if (res?.added != null) Alert.alert('Reorder', `${res.added} item(s) added to cart`);
      load();
    } catch (e) { Alert.alert('Error', e.message); }
    finally { setBusy(false); }
  };

  const cancelOrder = () => Alert.alert('Cancel order', 'Request cancellation of this order?', [
    { text: 'Keep order', style: 'cancel' },
    { text: 'Cancel order', style: 'destructive', onPress: () => act(`/orders/${orderNumber}/cancel`, {}, 'Cancellation requested') },
  ]);

  const payNow = async () => {
    if (!resumePayment?.razorpayOrderId) return;
    if (!isRazorpayAvailable()) {
      Alert.alert('Online payment unavailable', 'Razorpay needs a development/production build of the app (not Expo Go). Your order remains pending.');
      return;
    }
    setPaying(true);
    try {
      const resp = await openRazorpayCheckout(resumePayment, {
        name: user?.fullName, email: user?.email, phone: user?.phone,
      });
      try {
        await api('/payments/razorpay/verify', {
          method: 'POST',
          body: {
            razorpayOrderId: resp.razorpay_order_id || resumePayment.razorpayOrderId,
            razorpayPaymentId: resp.razorpay_payment_id,
            razorpaySignature: resp.razorpay_signature,
          },
        });
        Alert.alert('Payment received', 'Your payment was confirmed.');
      } catch (verifyErr) {
        Alert.alert('Payment pending', verifyErr.message || 'We could not confirm your payment yet — it may still be processing.');
      }
      load();
    } catch (e) {
      if (e.code !== 'PAYMENT_CANCELLED') Alert.alert('Payment failed', e.message || 'Please try again.');
    } finally {
      setPaying(false);
    }
  };

  if (error) return <ErrorState message={error?.message} onRetry={load} />;
  if (!order) return <View style={{ padding: 16 }}><ListSkeleton height={80} /></View>;

  const o = order;
  const totals = o.totals || {};
  const stepIdx = STATUS_STEPS.indexOf(o.status);
  const addr = o.deliveryAddress || {};

  return (
    <ScrollView contentContainerStyle={{ padding: 14, paddingBottom: 40, gap: 12 }}>
      <View style={{ flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' }}>
        <Text style={{ fontSize: 18, fontWeight: '800', color: COLORS.ink, fontVariant: ['tabular-nums'] }}>{o.orderNumber}</Text>
        <Badge tone="brand">{ORDER_STATUS_LABELS[o.status] || (o.status || '').replace(/_/g, ' ')}</Badge>
      </View>
      <Muted>{o.store?.name || 'Outlet'} · {formatDateTime(totals.placedAt || o.createdAt)}</Muted>

      {/* timeline */}
      <Card>
        <View style={{ flexDirection: 'row', alignItems: 'center' }}>
          {STATUS_STEPS.map((s, i) => (
            <React.Fragment key={s}>
              <View style={[styles.dot, i <= stepIdx && { backgroundColor: COLORS.brand }]}>
                <Text style={[styles.dotText, i <= stepIdx && { color: '#fff' }]}>{i + 1}</Text>
              </View>
              {i < STATUS_STEPS.length - 1 ? <View style={[styles.line, i < stepIdx && { backgroundColor: COLORS.brand }]} /> : null}
            </React.Fragment>
          ))}
        </View>
        <View style={{ flexDirection: 'row', justifyContent: 'space-between', marginTop: 4 }}>
          <Muted style={{ fontSize: 10 }}>Placed</Muted><Muted style={{ fontSize: 10 }}>Delivered</Muted>
        </View>
      </Card>

      <Card>
        <Text style={{ fontWeight: '700', color: COLORS.ink, marginBottom: 6 }}>Items</Text>
        {(o.items || []).map((i) => (
          <View key={i.id || i.variantId} style={styles.itemRow}>
            <View style={{ flex: 1 }}>
              <Text style={{ fontSize: 14, fontWeight: '600', color: COLORS.ink }}>{i.productName}</Text>
              <Muted>{[i.variantName, i.sku].filter(Boolean).join(' · ')} × {qty(i.quantity)}</Muted>
            </View>
            <Text style={{ fontWeight: '700', color: COLORS.ink }}>{money(i.lineTotal)}</Text>
          </View>
        ))}
        <View style={styles.totals}>
          <Row k="Subtotal" v={money(totals.subtotal)} />
          {Number(totals.discountAmount) > 0 ? <Row k="Discount" v={`−${money(totals.discountAmount)}`} /> : null}
          <Row k="Delivery" v={Number(totals.deliveryFee) === 0 ? 'Free' : money(totals.deliveryFee)} />
          {Number(totals.taxAmount) > 0 ? <Row k="Taxes" v={money(totals.taxAmount)} /> : null}
          <View style={[styles.itemRow, { borderTopWidth: 1, borderTopColor: COLORS.line, paddingTop: 8, marginTop: 4 }]}>
            <Text style={{ fontWeight: '800', color: COLORS.ink }}>Total</Text>
            <Text style={{ fontWeight: '800', color: COLORS.ink }}>{money(totals.totalAmount ?? totals.grandTotal)}</Text>
          </View>
        </View>
      </Card>

      <Card>
        <Text style={{ fontWeight: '700', color: COLORS.ink, marginBottom: 4 }}>Delivery</Text>
        <Muted>{[addr.line1, addr.area, addr.city, addr.pincode].filter(Boolean).join(', ') || '—'}</Muted>
        {o.delivery?.status ? <Muted style={{ marginTop: 4 }}>Status: {o.delivery.status}{o.delivery.riderName ? ` · ${o.delivery.riderName}` : ''}</Muted> : null}
      </Card>
      <Card>
        <Text style={{ fontWeight: '700', color: COLORS.ink, marginBottom: 4 }}>Payment</Text>
        <Muted>{o.paymentMethod === 'COD' ? 'Cash on delivery' : o.paymentMethod}{o.paymentStatus ? ` · ${o.paymentStatus}` : ''}</Muted>
        {resumePayment?.razorpayOrderId ? (
          <View style={{ marginTop: 10 }}>
            <PrimaryButton title={paying ? 'Opening payment…' : 'Complete payment'} onPress={payNow} loading={paying} />
          </View>
        ) : null}
      </Card>

      {(o.statusHistory || []).length > 0 && (
        <Card>
          <Text style={{ fontWeight: '700', color: COLORS.ink, marginBottom: 6 }}>History</Text>
          {o.statusHistory.map((h, i) => (
            <View key={i} style={styles.histRow}>
              <Text style={{ flex: 1, fontSize: 13, color: COLORS.inkSoft }}>{ORDER_STATUS_LABELS[h.toStatus] || h.toStatus}{h.note ? ` — ${h.note}` : ''}</Text>
              <Muted style={{ fontSize: 11 }}>{formatDateTime(h.createdAt)}</Muted>
            </View>
          ))}
        </Card>
      )}

      <View style={{ flexDirection: 'row', gap: 10 }}>
        {CANCELABLE.has(o.status) ? <View style={{ flex: 1 }}><SecondaryButton title="Cancel order" onPress={cancelOrder} disabled={busy} /></View> : null}
        <View style={{ flex: 1 }}><PrimaryButton title="Reorder" onPress={() => act(`/orders/${orderNumber}/reorder`, {}, null)} loading={busy} /></View>
      </View>
    </ScrollView>
  );
}

function Row({ k, v }) {
  if (v == null || v === '') return null;
  return <View style={[styles.itemRow, { paddingVertical: 2 }]}><Muted>{k}</Muted><Text style={{ fontVariant: ['tabular-nums'] }}>{v}</Text></View>;
}

const styles = StyleSheet.create({
  dot: { width: 22, height: 22, borderRadius: 11, backgroundColor: COLORS.line, alignItems: 'center', justifyContent: 'center' },
  dotText: { fontSize: 10, fontWeight: '800', color: COLORS.muted },
  line: { flex: 1, height: 2, backgroundColor: COLORS.line, marginHorizontal: 4 },
  itemRow: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', paddingVertical: 6, gap: 8 },
  totals: { marginTop: 8, borderTopWidth: 1, borderTopColor: COLORS.line, paddingTop: 8 },
  histRow: { flexDirection: 'row', justifyContent: 'space-between', paddingVertical: 3, gap: 8 },
});
