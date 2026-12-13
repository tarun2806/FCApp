import React, { useEffect, useMemo, useState } from 'react';
import { Alert, KeyboardAvoidingView, Platform, Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import * as SecureStore from 'expo-secure-store';
import { useNavigation } from '@react-navigation/native';

import { api, newIdempotencyKey } from '../lib/api';
import { useAuth } from '../lib/auth';
import { useCart } from '../lib/cart';
import { fingerprintOf, getAttempt, isRetryablePlaceError,
  isTerminalPaymentState, putAttempt, deleteAttempt } from '../lib/checkoutKey';
import { isRazorpayAvailable, openRazorpayCheckout } from '../lib/razorpay';
import { verifyRazorpayPayment } from '../lib/payments';
import { useConnectivity } from '../lib/connectivity';
import { COLORS, money } from '../lib/format';
import { Card, EmptyState, ErrorState, Field, H2, Input, Muted, PrimaryButton } from '../components/ui';
import { outletBlockedReason, useStoreStatus } from '../lib/storeStatus';

export default function CheckoutScreen() {
  const navigation = useNavigation();
  const { isAuthed, user } = useAuth();
  const { cart, refresh } = useCart();
  const conn = useConnectivity();
  const outlet = useStoreStatus(cart?.storeId);
  const outletBlocked = outletBlockedReason(outlet);

  const [addresses, setAddresses] = useState([]);
  const [addressId, setAddressId] = useState(null);
  const [showNewAddr, setShowNewAddr] = useState(false);
  const [addrForm, setAddrForm] = useState({ label: 'Home', contactName: user?.fullName || '', contactPhone: user?.phone || '', line1: '', area: '', city: 'Bengaluru', state: 'Karnataka', pincode: '' });
  const [coupon, setCoupon] = useState('');
  const [paymentMethod, setPaymentMethod] = useState('COD');
  const [quote, setQuote] = useState(null);
  const [state, setState] = useState('loading');
  const [error, setError] = useState(null);
  const [placing, setPlacing] = useState(false);
  const [savingAddr, setSavingAddr] = useState(false);
  const [placeError, setPlaceError] = useState('');
  const [paying, setPaying] = useState(false);

  useEffect(() => {
    if (!isAuthed) return;
    api('/addresses').then((r) => {
      // Defensive: legacy duplicate rows may exist until admin dedupe runs —
      // show each distinct address once, preferring the default/first row.
      const seen = new Set();
      const list = (r.content || r || []).filter((a) => {
        const key = [a.line1, a.line2, a.area, a.city, a.pincode].map((s) => (s || '').trim().toLowerCase().replace(/\s+/g, ' ')).join('|');
        if (seen.has(key)) return false;
        seen.add(key); return true;
      });
      setAddresses(list);
      const def = list.find((a) => a.isDefault) || list[0];
      if (def) setAddressId(def.id);
    }).catch(() => {});
  }, [isAuthed]);

  const quoteBody = useMemo(() => ({
    addressId: addressId || undefined,
    couponCode: coupon || undefined,
    paymentMethod,
  }), [addressId, coupon, paymentMethod]);

  const loadQuote = async () => {
    if (!addressId) { setQuote(null); setState('ready'); return; }
    setState('loading'); setError(null);
    try {
      const q = await api('/checkout/quote', { method: 'POST', body: quoteBody });
      setQuote(q);
      setState('ready');
      if (q.paymentMethods?.length && !q.paymentMethods.includes(paymentMethod)) setPaymentMethod(q.paymentMethods[0]);
    } catch (e) { setError(e); setState('error'); }
  };

  useEffect(() => { loadQuote(); }, [quoteBody]); // eslint-disable-line react-hooks/exhaustive-deps

  const createAddress = async () => {
    if (savingAddr) return;
    setSavingAddr(true);
    try {
      const a = await api('/addresses', { method: 'POST', body: addrForm });
      if (a.matchedExisting) {
        setAddresses((x) => (x.some((e) => e.id === a.id) ? x : [...x, a]));
        setAddressId(a.id);
        Alert.alert('Already saved', 'This address is already saved — selected it for you.');
      } else {
        setAddresses((x) => [...x, a]);
        setAddressId(a.id);
        Alert.alert('Saved', 'Address saved');
      }
      setShowNewAddr(false);
    } catch (e) { Alert.alert('Error', e.message); }
    finally { setSavingAddr(false); }
  };

  // One idempotency key per checkout ATTEMPT, persisted in SecureStore before
  // the request is sent — keyed by a fingerprint of user+outlet+address+
  // method+coupon+cart so a different cart can never reuse it. The record
  // survives app termination and is retired only at a terminal state:
  //   COD order placed          -> delete (checkout complete, payment is external)
  //   ONLINE order, pay pending -> KEEP {key, orderNumber} for recovery
  //   payment verified/failed/cancelled -> OrderConfirmedScreen deletes it
  const ATTEMPT_STORE_KEY = 'f2c_checkout_attempt';

  const loadAttemptStore = async () => {
    const raw = await SecureStore.getItemAsync(ATTEMPT_STORE_KEY).catch(() => null);
    try { return raw ? JSON.parse(raw) : { attempts: {} }; }
    catch { return { attempts: {} }; }
  };
  const saveAttemptStore = (store) =>
    SecureStore.setItemAsync(ATTEMPT_STORE_KEY, JSON.stringify(store)).catch(() => {});

  const attemptFingerprint = () => fingerprintOf({
    userId: user?.id,
    storeId: cart?.storeId,
    addressId,
    paymentMethod,
    couponCode: coupon,
    items: (cart?.items || []).map((i) => ({ variantId: i.variantId, productId: i.productId, quantity: i.quantity })),
  });

  const placeOrder = async () => {
    if (placing || paying) return;
    // Never create an ONLINE order when the native SDK cannot launch — COD
    // stays available, and no pending-payment order is orphaned.
    if (paymentMethod !== 'COD' && !isRazorpayAvailable()) {
      setPlaceError('Online payment needs an app build with the Razorpay module (not available in Expo Go). Switch to Cash on Delivery or use a development/production build.');
      return;
    }
    if (outletBlocked) {
      setPlaceError(outletBlocked);
      return;
    }
    if (!conn.online) {
      setPlaceError('You appear to be offline. Checkout requires a live connection — your cart is preserved.');
      return;
    }
    setPlacing(true); setPlaceError('');
    try {
      const fingerprint = attemptFingerprint();
      let store = await loadAttemptStore();
      const existing = getAttempt(store, fingerprint);

      // This exact checkout already produced an order (e.g. app was killed
      // while Razorpay was open). Never place a second order — recover it.
      if (existing?.orderNumber) {
        let terminal = false;
        try {
          const o = await api(`/orders/${existing.orderNumber}`);
          const ps = o?.paymentStatus || o?.payment?.status || o?.status;
          terminal = isTerminalPaymentState(ps);
        } catch { terminal = false; } // can't verify -> treat as still pending
        if (terminal) {
          store = deleteAttempt(store, fingerprint);
          await saveAttemptStore(store);
        } else {
          navigation.replace('OrderConfirmed', {
            orderNumber: existing.orderNumber,
            paymentMethod: existing.paymentMethod || paymentMethod,
            resumeInfo: 'This checkout already has an order — complete or check its payment below.',
          });
          return;
        }
      }

      // The map key IS the fingerprint — reuse the stored key directly.
      const key = existing?.key || newIdempotencyKey();
      // Persist BEFORE sending — a crash/timeout after this point must still
      // replay the same key on the next attempt.
      store = putAttempt(store, fingerprint, { key, paymentMethod });
      await saveAttemptStore(store);

      const placed = await api('/checkout/place', { method: 'POST', body: quoteBody, idemKey: key });
      await refresh();

      if (paymentMethod === 'COD') {
        // Terminal for the checkout attempt — safe to retire the key.
        store = deleteAttempt(store, fingerprint);
        await saveAttemptStore(store);
        navigation.replace('OrderConfirmed', { orderNumber: placed.orderNumber, payment: placed.payment });
        return;
      }

      // ONLINE: order created but payment unresolved — KEEP the recovery
      // record (key + orderNumber) until payment reaches a terminal state.
      store = putAttempt(store, fingerprint, { key, orderNumber: placed.orderNumber, paymentMethod });
      await saveAttemptStore(store);

      if (placed.payment?.razorpayOrderId) {
        await payOnline(placed);
      } else {
        // ONLINE order exists but the provider order id is missing/malformed.
        // Never fall through to a COD-style confirmation: show an honest
        // payment-initialization error and keep the order recoverable.
        navigation.replace('OrderConfirmed', {
          orderNumber: placed.orderNumber,
          payment: placed.payment,
          paymentMethod,
          initError: 'We could not initialize online payment for this order. It remains pending — check its status below or try again from Orders.',
        });
      }
    } catch (e) {
      if (e.code === 'CART_MIGRATION_REQUIRED' || /migration/i.test(e.message || '')) {
        navigation.navigate('Migration');
      } else {
        // Keep the stored key for retryable failures (timeout/5xx/network) so a
        // retry replays the same order. Definitive 4xx rejections are terminal
        // for this attempt — retire the record so a corrected cart gets a fresh one.
        if (!isRetryablePlaceError(e)) {
          const store = await loadAttemptStore();
          await saveAttemptStore(deleteAttempt(store, attemptFingerprint()));
        }
        setPlaceError(e.message || 'Could not place order');
      }
    } finally { setPlacing(false); }
  };

  // Online flow: SDK checkout → backend signature verification → authoritative status.
  // The order already exists; failure/cancel leaves it recoverable via OrderConfirmed.
  const payOnline = async (placed) => {
    setPlacing(false);
    setPaying(true);
    try {
      const resp = await openRazorpayCheckout(placed.payment, {
        name: user?.fullName, email: user?.email, phone: user?.phone,
      });
      // SDK success is NOT proof of payment — backend verifies the signature.
      try {
        const result = await verifyRazorpayPayment(placed.payment, resp);
        navigation.replace('OrderConfirmed', {
          orderNumber: placed.orderNumber,
          payment: placed.payment,
          paymentMethod,
          verified: result?.status === 'PAID' || result?.paymentStatus === 'PAID',
        });
      } catch (verifyErr) {
        // Signature verification failed or network dropped after SDK success.
        // Order remains PENDING_PAYMENT — OrderConfirmed offers status recovery.
        navigation.replace('OrderConfirmed', {
          orderNumber: placed.orderNumber,
          payment: placed.payment,
          paymentMethod,
          verifyError: verifyErr.message,
        });
      }
    } catch (payErr) {
      if (payErr.code === 'UNAVAILABLE') {
        // Expo Go / missing native module — keep the order, surface honest state.
        navigation.replace('OrderConfirmed', {
          orderNumber: placed.orderNumber,
          payment: placed.payment,
          paymentMethod,
          payUnavailable: true,
        });
      } else {
        // Cancelled or failed — order persists; customer can retry payment later.
        navigation.replace('OrderConfirmed', {
          orderNumber: placed.orderNumber,
          payment: placed.payment,
          paymentMethod,
          payError: payErr.code === 'PAYMENT_CANCELLED' ? 'Payment was cancelled.' : (payErr.message || 'Payment failed.'),
        });
      }
    } finally {
      setPaying(false);
    }
  };

  if (!isAuthed) {
    return <EmptyState title="Sign in to checkout" body="You need an account to place an order." action={<PrimaryButton title="Sign in" onPress={() => navigation.getParent()?.navigate('Profile', { screen: 'Login' })} />} />;
  }
  if (!cart?.items?.length) {
    return <EmptyState title="Nothing to check out" body="Your cart is empty." action={<PrimaryButton title="Browse products" onPress={() => navigation.getParent()?.navigate('Categories')} />} />;
  }

  const methods = quote?.paymentMethods || ['COD'];

  return (
    <KeyboardAvoidingView style={{ flex: 1 }} behavior={Platform.OS === 'ios' ? 'padding' : 'height'} keyboardVerticalOffset={Platform.OS === 'ios' ? 88 : 0}>
    <ScrollView style={{ flex: 1, backgroundColor: COLORS.canvas }} contentContainerStyle={{ padding: 14, paddingBottom: 40 }} keyboardShouldPersistTaps="handled">
      {/* Address */}
      <Card>
        <H2>1. Delivery address</H2>
        <View style={{ marginTop: 10, gap: 8 }}>
          {addresses.map((a) => (
            <Pressable key={a.id} onPress={() => setAddressId(a.id)} style={[styles.option, addressId === a.id && styles.optionActive]}>
              <View style={[styles.radio, addressId === a.id && styles.radioActive]} />
              <View style={{ flex: 1 }}>
                <Text style={{ fontSize: 13, fontWeight: '700', color: COLORS.ink }}>{a.label}{a.isDefault ? '  · Default' : ''}</Text>
                <Muted>{a.line1}{a.area ? `, ${a.area}` : ''}, {a.city} {a.pincode}</Muted>
              </View>
            </Pressable>
          ))}
          <Pressable onPress={() => setShowNewAddr(!showNewAddr)}><Text style={styles.link}>+ Add new address</Text></Pressable>
          {showNewAddr && (
            <View style={{ gap: 4, marginTop: 6 }}>
              <View style={{ flexDirection: 'row', gap: 10 }}>
                <View style={{ flex: 1 }}><Field label="Label"><Input value={addrForm.label} onChangeText={(v) => setAddrForm({ ...addrForm, label: v })} /></Field></View>
                <View style={{ flex: 1 }}><Field label="Pincode"><Input keyboardType="number-pad" maxLength={6} value={addrForm.pincode} onChangeText={(v) => setAddrForm({ ...addrForm, pincode: v.replace(/\D/g, '') })} /></Field></View>
              </View>
              <Field label="Contact name"><Input value={addrForm.contactName} onChangeText={(v) => setAddrForm({ ...addrForm, contactName: v })} /></Field>
              <Field label="Contact phone"><Input keyboardType="phone-pad" maxLength={10} value={addrForm.contactPhone.replace(/\D/g, '').slice(-10)} onChangeText={(v) => setAddrForm({ ...addrForm, contactPhone: v.replace(/\D/g, '').slice(0, 10) })} /></Field>
              <Field label="Address line"><Input value={addrForm.line1} onChangeText={(v) => setAddrForm({ ...addrForm, line1: v })} /></Field>
              <Field label="Area"><Input value={addrForm.area} onChangeText={(v) => setAddrForm({ ...addrForm, area: v })} /></Field>
              <PrimaryButton title={savingAddr ? 'Saving…' : 'Save address'} onPress={createAddress} loading={savingAddr} disabled={savingAddr} />
            </View>
          )}
          {!addressId && <Text style={{ color: COLORS.warning, fontSize: 12 }}>Select or add a delivery address to see pricing.</Text>}
        </View>
      </Card>

      {/* Payment */}
      <Card style={{ marginTop: 12 }}>
        <H2>2. Payment method</H2>
        <View style={{ marginTop: 10, gap: 8 }}>
          {methods.map((m) => (
            <Pressable key={m} onPress={() => setPaymentMethod(m)} style={[styles.option, paymentMethod === m && styles.optionActive]}>
              <View style={[styles.radio, paymentMethod === m && styles.radioActive]} />
              <View style={{ flex: 1 }}>
                <Text style={{ fontSize: 14, fontWeight: '600', color: COLORS.ink }}>{m === 'COD' ? 'Cash on Delivery' : 'Online payment (UPI, cards, netbanking)'}</Text>
                {m !== 'COD' && !isRazorpayAvailable() && (
                  <Muted>Requires app build — online payment is unavailable in Expo Go.</Muted>
                )}
              </View>
            </Pressable>
          ))}
        </View>
      </Card>

      {/* Summary */}
      <Card style={{ marginTop: 12 }}>
        <H2>3. Order summary</H2>
        {state === 'loading' && <Muted style={{ marginTop: 8 }}>Calculating…</Muted>}
        {state === 'error' && <View style={{ marginTop: 8 }}><ErrorState message={error?.message} onRetry={loadQuote} /></View>}
        {quote && (
          <View style={{ marginTop: 10, gap: 6 }}>
            <View style={styles.sumRow}><Muted>Items ({quote.items?.length})</Muted><Text style={styles.sumVal}>{money(quote.itemsSubtotal)}</Text></View>
            {Number(quote.discountTotal) > 0 && <View style={styles.sumRow}><Text style={{ color: COLORS.success }}>Discount{quote.coupon?.code ? ` (${quote.coupon.code})` : ''}</Text><Text style={[styles.sumVal, { color: COLORS.success }]}>−{money(quote.discountTotal)}</Text></View>}
            <View style={styles.sumRow}><Muted>Delivery{quote.delivery?.etaMinutes ? ` · ${quote.delivery.etaMinutes} min` : ''}</Muted><Text style={styles.sumVal}>{Number(quote.deliveryCharge) === 0 ? 'Free' : money(quote.deliveryCharge)}</Text></View>
            {Number(quote.taxTotal) > 0 && <View style={styles.sumRow}><Muted>Taxes</Muted><Text style={styles.sumVal}>{money(quote.taxTotal)}</Text></View>}
            <View style={[styles.sumRow, { borderTopWidth: 1, borderTopColor: COLORS.line, paddingTop: 10, marginTop: 4 }]}>
              <Text style={{ fontWeight: '700' }}>Total</Text>
              <Text style={{ fontSize: 20, fontWeight: '800', color: COLORS.ink }}>{money(quote.grandTotal)}</Text>
            </View>
            {quote.storeName && <Muted>Fulfilled by {quote.storeName} outlet</Muted>}
          </View>
        )}
        <View style={{ flexDirection: 'row', gap: 8, marginTop: 10 }}>
          <Input style={{ flex: 1 }} placeholder="Coupon code" autoCapitalize="characters" value={coupon} onChangeText={(v) => setCoupon(v.toUpperCase())} />
        </View>
        {!!outletBlocked && <Text style={{ color: COLORS.danger, fontSize: 13, marginTop: 10 }}>{outletBlocked}</Text>}
        {!!placeError && <Text style={{ color: COLORS.danger, fontSize: 13, marginTop: 10 }}>{placeError}</Text>}
        <View style={{ marginTop: 12 }}>
          <PrimaryButton title={paying ? 'Complete payment in Razorpay…' : placing ? 'Placing order…' : paymentMethod === 'COD' ? 'Place Order (COD)' : 'Confirm & Pay'}
            onPress={placeOrder} loading={placing || paying} disabled={!addressId || !quote?.eligible || !!outletBlocked} />
        </View>
        {!quote?.eligible && quote?.issues?.length > 0 && <Text style={{ color: COLORS.danger, fontSize: 12, marginTop: 8 }}>{quote.issues[0]}</Text>}
      </Card>
    </ScrollView>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  option: { flexDirection: 'row', alignItems: 'flex-start', gap: 10, borderWidth: 1, borderColor: COLORS.line, borderRadius: 10, padding: 12, backgroundColor: '#fff' },
  optionActive: { borderColor: COLORS.brand, backgroundColor: COLORS.brandSoft },
  radio: { width: 18, height: 18, borderRadius: 9, borderWidth: 2, borderColor: COLORS.line, marginTop: 2 },
  radioActive: { borderColor: COLORS.brand, backgroundColor: COLORS.brand },
  link: { color: COLORS.brand, fontWeight: '600', fontSize: 13, marginTop: 4 },
  sumRow: { flexDirection: 'row', justifyContent: 'space-between' },
  sumVal: { fontWeight: '600', color: COLORS.ink },
});
