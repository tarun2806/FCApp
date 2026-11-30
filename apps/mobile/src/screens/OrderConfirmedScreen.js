import React, { useCallback, useEffect, useState } from 'react';
import { ActivityIndicator, StyleSheet, Text, View } from 'react-native';
import * as SecureStore from 'expo-secure-store';
import { useNavigation, useRoute } from '@react-navigation/native';

import { api } from '../lib/api';
import { COLORS } from '../lib/format';
import { deleteAttempt, isTerminalPaymentState } from '../lib/checkoutKey';
import { Muted, PrimaryButton, SecondaryButton } from '../components/ui';

const ATTEMPT_STORE_KEY = 'f2c_checkout_attempt';

// Retire the persisted checkout attempt once the order/payment reaches an
// authoritative terminal state (PAID/FAILED/CANCELLED/…). While pending, the
// record stays so a restarted app can recover the same order — never a dup.
async function retireAttemptForOrder(orderNumber) {
  try {
    const raw = await SecureStore.getItemAsync(ATTEMPT_STORE_KEY);
    if (!raw) return;
    const store = JSON.parse(raw);
    const attempts = store.attempts || {};
    const fp = Object.keys(attempts).find((k) => attempts[k].orderNumber === orderNumber);
    if (fp) {
      await SecureStore.setItemAsync(ATTEMPT_STORE_KEY,
        JSON.stringify(deleteAttempt(store, fp)));
    }
  } catch { /* best-effort cleanup */ }
}

export default function OrderConfirmedScreen() {
  const navigation = useNavigation();
  const route = useRoute();
  const { orderNumber, payment, verified, verifyError, payError, payUnavailable,
    paymentMethod, initError, resumeInfo } = route.params || {};
  // ONLINE is authoritative from the checkout attempt — a missing
  // razorpayOrderId must NOT downgrade the order to a COD confirmation.
  const online = paymentMethod === 'ONLINE' || !!payment?.razorpayOrderId;
  const [status, setStatus] = useState(verified ? 'PAID' : null);
  const [checking, setChecking] = useState(false);
  const [checkError, setCheckError] = useState('');

  // Poll authoritative order status once on mount for online orders —
  // covers webhook/webhook-reconcile already completing the payment.
  const checkStatus = useCallback(async () => {
    if (!orderNumber) return;
    setChecking(true); setCheckError('');
    try {
      const o = await api(`/orders/${orderNumber}`);
      const ps = o?.paymentStatus || o?.payment?.status;
      if (ps === 'PAID' || ps === 'SUCCESS' || o?.status === 'PAID') setStatus('PAID');
      else setStatus(ps || o?.status || 'PENDING');
      // Authoritative terminal state -> the checkout attempt is complete;
      // safe to drop its persisted recovery record.
      if (isTerminalPaymentState(ps) || isTerminalPaymentState(o?.status)) {
        retireAttemptForOrder(orderNumber);
      }
    } catch (e) {
      setCheckError(e.message || 'Could not check status');
    } finally {
      setChecking(false);
    }
  }, [orderNumber]);

  useEffect(() => {
    if (online && !verified) checkStatus();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const paid = status === 'PAID';
  const pending = online && !paid;

  return (
    <View style={styles.screen}>
      <View style={styles.center}>
        <Text style={styles.check}>{paid ? '✅' : '🧾'}</Text>
        <Text style={styles.title}>{paid ? 'Payment received!' : 'Order placed!'}</Text>
        <Text style={styles.orderNo}>{orderNumber}</Text>
        {payUnavailable && (
          <Muted style={{ textAlign: 'center', marginTop: 8 }}>
            Online payment needs an app build (not Expo Go). Your order {orderNumber} is reserved — open it later from Orders to complete payment, or pay cash on delivery if enabled.
          </Muted>
        )}
        {!payUnavailable && pending && (
          <Muted style={{ textAlign: 'center', marginTop: 8 }}>
            {resumeInfo ? `${resumeInfo} ` : ''}
            {initError ? `${initError} ` : ''}
            {payError ? `${payError} ` : ''}
            {verifyError ? 'We could not confirm your payment yet — it may still be processing. ' : ''}
            {checking ? 'Checking payment status…' : 'Online payment is pending verification. Tap below to check again — the backend confirms payment automatically via webhook.'}
          </Muted>
        )}
        {!online && (
          <Muted style={{ textAlign: 'center', marginTop: 8 }}>Pay cash on delivery. Track your order anytime from the Orders tab.</Muted>
        )}
        {checkError ? <Text style={{ color: COLORS.danger, fontSize: 12, marginTop: 8, textAlign: 'center' }}>{checkError}</Text> : null}
        <View style={{ gap: 10, marginTop: 24, width: '100%' }}>
          {pending && !checking && <SecondaryButton title="Check payment status" onPress={checkStatus} />}
          {checking && <ActivityIndicator color={COLORS.brand} />}
          <PrimaryButton title="View order" onPress={() => navigation.reset({ index: 0, routes: [{ name: 'Main' }] })} />
          <SecondaryButton title="Continue shopping" onPress={() => navigation.reset({ index: 0, routes: [{ name: 'Main' }] })} />
        </View>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: COLORS.canvas },
  center: { flex: 1, alignItems: 'center', justifyContent: 'center', padding: 24 },
  check: { fontSize: 56 },
  title: { fontSize: 24, fontWeight: '800', color: COLORS.ink, marginTop: 12 },
  orderNo: { fontSize: 16, fontWeight: '700', color: COLORS.brand, marginTop: 4 },
});
