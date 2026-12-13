import React, { useCallback, useEffect, useState } from 'react';
import { FlatList, Pressable, RefreshControl, StyleSheet, Text, TextInput, View } from 'react-native';
import { useNavigation } from '@react-navigation/native';

import { api, newIdempotencyKey } from '../lib/api';
import { getGuestToken } from '../lib/guestCart';
import { outletBlockedReason, useStoreStatus } from '../lib/storeStatus';
import { useAuth } from '../lib/auth';
import { useCart } from '../lib/cart';
import { COLORS, money, qty } from '../lib/format';
import { EmptyState, ErrorState, Muted, PrimaryButton, SecondaryButton, Stepper } from '../components/ui';

export default function CartScreen() {
  const navigation = useNavigation();
  const { isAuthed, ready } = useAuth();
  const { cart, refresh, refreshContext, setQuantity, pendingSync, syncing } = useCart();
  const [coupon, setCoupon] = useState('');
  const [couponInfo, setCouponInfo] = useState(null);
  const [couponError, setCouponError] = useState('');
  const [busy, setBusy] = useState(false);
  const [issues, setIssues] = useState([]);
  const [refreshing, setRefreshing] = useState(false);
  const outlet = useStoreStatus(cart?.storeId);
  const outletBlocked = outletBlockedReason(outlet);

  useEffect(() => { if (ready) { refresh(); refreshContext(); } }, [ready, refresh, refreshContext]);

  const onRefresh = async () => { setRefreshing(true); await refresh(); await refreshContext(); setRefreshing(false); };

  if (!ready) return null;
  // Guests browse and build a cart without signing in; checkout shows the
  // sign-in gate (CheckoutScreen) and the cart merges after authentication.
  const guestOpts = async () => (isAuthed ? {} : { auth: false, guestToken: await getGuestToken() });
  if (!cart) return <View style={{ flex: 1, justifyContent: 'center' }}><Muted style={{ textAlign: 'center' }}>Loading cart…</Muted></View>;
  if (!cart.items?.length) {
    return (
      <EmptyState title="Your cart is empty" body="Fresh produce is waiting."
        action={<PrimaryButton title="Start shopping" onPress={() => navigation.getParent()?.navigate('Categories')} />} />
    );
  }

  const applyCoupon = async () => {
    setCouponError(''); setCouponInfo(null); setBusy(true);
    try {
      const res = await api('/coupons/validate', { method: 'POST', ...(await guestOpts()), body: { code: coupon.trim(), storeId: cart.storeId, cartSubtotal: cart.totals?.itemsSubtotal } });
      if (res.valid) setCouponInfo({ code: coupon.trim(), discountAmount: res.discountAmount });
      else setCouponError(res.reason || 'Coupon is not valid');
    } catch (e) { setCouponError(e.message); }
    finally { setBusy(false); }
  };

  const checkout = async () => {
    setBusy(true);
    try {
      const v = await api('/cart/validate', { method: 'POST', ...(await guestOpts()) });
      setIssues(v.issues || []);
      if (v?.migrationRequired) {
        navigation.navigate('Migration');
      } else if (v && !v.valid) {
        // show issues inline
      } else {
        navigation.navigate('Checkout');
      }
    } catch (e) { setIssues([{ message: e.message }]); }
    finally { setBusy(false); }
  };

  const subtotal = Number(cart.totals?.itemsSubtotal || 0);

  return (
    <View style={{ flex: 1, backgroundColor: COLORS.canvas }}>
      <FlatList
        data={cart.items}
        keyboardShouldPersistTaps="handled"
        keyExtractor={(i) => String(i.variantId ?? `p${i.productId}`)}
        contentContainerStyle={{ padding: 14, paddingBottom: 20, gap: 10 }}
        refreshControl={<RefreshControl refreshing={refreshing} onRefresh={onRefresh} tintColor={COLORS.brand} />}
        ListHeaderComponent={
          <View style={{ gap: 10, marginBottom: 4 }}>
            <View style={styles.banner}>
              <Text style={styles.bannerText}>Items from <Text style={{ fontWeight: '700' }}>{cart.storeName || 'selected outlet'}</Text></Text>
              <Pressable onPress={() => navigation.getParent()?.navigate('Location')}><Text style={styles.bannerLink}>Change</Text></Pressable>
            </View>
            {outletBlocked && (
              <View style={styles.blockedBanner}>
                <Text style={styles.blockedText}>{outletBlocked} You can keep your cart — checkout will be available when the outlet reopens.</Text>
              </View>
            )}
            {issues.length > 0 && (
              <Pressable style={styles.warnBanner} onPress={() => navigation.navigate('Migration')}>
                <Text style={styles.warnText}>Some items need attention — review cart</Text>
              </Pressable>
            )}
            {pendingSync > 0 && (
              <View style={styles.pendingBanner}>
                <Text style={styles.pendingText}>
                  {syncing ? `Syncing ${pendingSync} offline change(s)…` : `${pendingSync} change(s) saved offline — prices and stock confirmed on reconnect.`}
                </Text>
              </View>
            )}
          </View>
        }
        renderItem={({ item }) => (
          <View style={styles.itemCard}>
            <View style={{ flex: 1 }}>
              <Text numberOfLines={1} style={styles.itemName}>
                {item.productName}
                {item.offlinePending ? <Text style={styles.pendingTag}> PENDING</Text> : null}
              </Text>
              <Muted>{item.variantName}{item.unit ? ` · ${item.unit}` : ''} · {money(item.unitPrice)} each</Muted>
              {item.availabilityStatus && !['IN_STOCK'].includes(item.availabilityStatus) && (
                <Text style={styles.itemWarn}>
                  {item.availabilityStatus === 'OUT_OF_STOCK' ? 'Out of stock' : item.availabilityStatus === 'LOW_STOCK' ? `Only ${qty(item.availableQty)} left` : item.availabilityStatus}
                </Text>
              )}
              <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginTop: 8 }}>
                <Stepper small value={item.quantity} min={0} max={item.availableQty != null ? Number(item.availableQty) : undefined}
                  onChange={(q) => setQuantity(item.variantId, q, { productId: item.productId, name: item.productName, unitPrice: item.unitPrice }).catch((e) => setIssues([{ message: e.message }]))} />
                <Text style={styles.itemTotal}>{money(item.lineTotal)}</Text>
              </View>
            </View>
          </View>
        )}
        ListFooterComponent={
          <View style={styles.summary}>
            <View style={{ flexDirection: 'row', gap: 8, marginTop: 4 }}>
              <TextInput style={[styles.input, { flex: 1 }]} placeholder="Coupon code" autoCapitalize="characters" value={coupon}
                onChangeText={(v) => setCoupon(v.toUpperCase())} />
              <Pressable style={styles.applyBtn} onPress={applyCoupon} disabled={busy || !coupon.trim()}>
                <Text style={styles.applyText}>Apply</Text>
              </Pressable>
            </View>
            {couponError ? <Text style={styles.error}>{couponError}</Text> : null}
            {couponInfo && (
              <View style={{ flexDirection: 'row', justifyContent: 'space-between', marginTop: 8 }}>
                <Text style={{ color: COLORS.success, fontSize: 13 }}>Coupon {couponInfo.code}</Text>
                <Pressable onPress={() => { setCouponInfo(null); setCoupon(''); }}><Text style={{ fontSize: 12, color: COLORS.muted, textDecorationLine: 'underline' }}>remove</Text></Pressable>
              </View>
            )}
            <View style={styles.totalRow}>
              <Text style={{ fontWeight: '700' }}>Estimated total</Text>
              <Text style={styles.total}>{money(subtotal - (couponInfo?.discountAmount ? Number(couponInfo.discountAmount) : 0))}</Text>
            </View>
            <Muted>Delivery fee and taxes calculated at checkout.</Muted>
            <View style={{ marginTop: 12 }}>
              <PrimaryButton title={busy ? 'Checking…' : outletBlocked ? 'Outlet unavailable' : 'Proceed to Checkout'} onPress={checkout} loading={busy} disabled={!!outletBlocked} />
            </View>
          </View>
        }
      />
    </View>
  );
}

const styles = StyleSheet.create({
  banner: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', backgroundColor: COLORS.brandSoft, borderRadius: 10, paddingHorizontal: 12, paddingVertical: 10 },
  bannerText: { fontSize: 13, color: COLORS.inkSoft, flex: 1 },
  bannerLink: { fontSize: 13, fontWeight: '700', color: COLORS.brand },
  warnBanner: { backgroundColor: COLORS.warningSoft, borderRadius: 10, padding: 12 },
  warnText: { color: COLORS.warning, fontSize: 13, fontWeight: '600' },
  pendingBanner: { backgroundColor: '#FFF7E6', borderRadius: 10, padding: 12, borderWidth: 1, borderColor: '#F0D9A8' },
  blockedBanner: { backgroundColor: COLORS.dangerSoft, borderRadius: 10, padding: 12, borderWidth: 1, borderColor: COLORS.danger },
  blockedText: { color: COLORS.danger, fontSize: 13, fontWeight: '600' },
  pendingText: { color: '#8A5A00', fontSize: 12, fontWeight: '600' },
  pendingTag: { color: '#8A5A00', fontSize: 9, fontWeight: '800' },
  itemCard: { flexDirection: 'row', backgroundColor: '#fff', borderWidth: 1, borderColor: COLORS.line, borderRadius: 12, padding: 12 },
  itemName: { fontSize: 14, fontWeight: '600', color: COLORS.ink },
  itemWarn: { color: COLORS.warning, fontSize: 11, fontWeight: '600', marginTop: 2 },
  itemTotal: { fontSize: 14, fontWeight: '700', color: COLORS.ink },
  summary: { backgroundColor: '#fff', borderWidth: 1, borderColor: COLORS.line, borderRadius: 14, padding: 14, marginTop: 6 },
  input: { borderWidth: 1, borderColor: COLORS.line, borderRadius: 10, paddingHorizontal: 12, paddingVertical: 10, fontSize: 14, color: COLORS.ink, backgroundColor: COLORS.canvas },
  applyBtn: { backgroundColor: COLORS.brand, borderRadius: 10, paddingHorizontal: 16, justifyContent: 'center' },
  applyText: { color: '#fff', fontWeight: '700', fontSize: 13 },
  error: { color: COLORS.danger, fontSize: 12, marginTop: 6 },
  totalRow: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', marginTop: 14, borderTopWidth: 1, borderTopColor: COLORS.line, paddingTop: 12 },
  total: { fontSize: 20, fontWeight: '800', color: COLORS.ink },
});
