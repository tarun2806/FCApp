import React, { useCallback, useEffect, useState } from 'react';
import { Alert, ScrollView, StyleSheet, Text, View } from 'react-native';

import { api, newIdempotencyKey } from '../lib/api';
import { useAuth } from '../lib/auth';
import { useCart } from '../lib/cart';
import { COLORS, money, qty } from '../lib/format';
import { Badge, Card, EmptyState, ErrorState, ListSkeleton, Muted, PrimaryButton, SecondaryButton } from '../components/ui';

const ACTION_LABEL = {
  RETAINED: 'Kept', UNAVAILABLE: 'Unavailable', QTY_REDUCED: 'Qty reduced',
  REPRICED: 'Price changed', REMOVED: 'Removed',
};
const ACTION_TONE = { RETAINED: 'success', UNAVAILABLE: 'danger', QTY_REDUCED: 'warning', REPRICED: 'info', REMOVED: 'danger' };

export default function MigrationScreen({ navigation }) {
  const { isAuthed, ready } = useAuth();
  const { cart, refresh, removeItem } = useCart();
  const [addresses, setAddresses] = useState([]);
  const [stores, setStores] = useState([]);
  const [target, setTarget] = useState(null); // {type:'address'|'store', id, label}
  const [preview, setPreview] = useState(null);
  const [state, setState] = useState('idle');
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!ready || !isAuthed) return;
    api('/addresses').then((r) => setAddresses(r?.content || r || [])).catch(() => {});
    api('/stores', { auth: false }).then((r) => setStores(Array.isArray(r) ? r : r?.content || [])).catch(() => {});
  }, [ready, isAuthed]);

  const runPreview = async () => {
    if (!target) { Alert.alert('Select a target', 'Choose a delivery address or outlet first.'); return; }
    setState('loading'); setError(null); setPreview(null);
    try {
      const body = target.type === 'address' ? { addressId: Number(target.id) } : { storeId: Number(target.id) };
      setPreview(await api('/cart/migration/preview', { method: 'POST', body }));
      setState('ready');
    } catch (e) { setError(e); setState('error'); }
  };

  const confirm = async () => {
    if (!preview?.migrationId) return;
    setBusy(true);
    try {
      if (preview.requiresItemRemoval) {
        for (const i of (preview.items || []).filter((x) => x.action === 'UNAVAILABLE' || x.action === 'REMOVED')) {
          if (i.variantId != null) { try { await removeItem(i.variantId, { productId: i.productId, name: i.productName }); } catch { /* gone */ } }
        }
        await refresh();
      }
      await api('/cart/migration/confirm', { method: 'POST', body: { migrationId: preview.migrationId }, idemKey: newIdempotencyKey() });
      await refresh();
      navigation.goBack();
      navigation.navigate?.('Checkout');
    } catch (e) {
      if (e.status === 409) { Alert.alert('Expired', 'This preview expired — please review again.'); setPreview(null); setState('idle'); }
      else Alert.alert('Error', e.message);
    } finally { setBusy(false); }
  };

  const cancel = async () => {
    setBusy(true);
    try { if (preview?.migrationId) await api('/cart/migration/cancel', { method: 'POST', body: { migrationId: preview.migrationId } }); } catch { /* best effort */ }
    finally { setBusy(false); navigation.goBack(); }
  };

  if (!ready) return null;
  if (!isAuthed) return <EmptyState title="Sign in to review cart changes" icon="🔄" />;
  if (!cart?.items?.length) return <EmptyState title="Your cart is empty" body="Nothing needs migrating." icon="🛒" />;

  const options = [
    ...addresses.map((a) => ({ type: 'address', id: a.id, label: `${a.label || 'Address'} — ${[a.area, a.city, a.pincode].filter(Boolean).join(', ')}` })),
    ...stores.filter((s) => String(s.id ?? s.storeId) !== String(cart.storeId)).map((s) => ({ type: 'store', id: s.id ?? s.storeId, label: `${s.name}${s.area ? ` (${s.area})` : ''}` })),
  ];

  return (
    <ScrollView contentContainerStyle={{ padding: 14, paddingBottom: 40, gap: 12 }}>
      <Text style={{ fontSize: 20, fontWeight: '800', color: COLORS.ink }}>Review cart changes</Text>
      <Muted>Your cart is priced for <Text style={{ fontWeight: '700' }}>{cart.storeName || 'the current outlet'}</Text>. Pick a target to preview what changes.</Muted>

      <Card>
        <Text style={{ fontWeight: '700', color: COLORS.ink, marginBottom: 8 }}>Migrate to</Text>
        {options.map((o) => (
          <PressableRow key={`${o.type}${o.id}`} label={o.label} selected={target?.type === o.type && String(target.id) === String(o.id)} onPress={() => setTarget(o)} />
        ))}
        {options.length === 0 && <Muted>No other addresses or outlets available.</Muted>}
        <View style={{ marginTop: 10 }}>
          <PrimaryButton title={state === 'loading' ? 'Checking…' : 'Preview changes'} onPress={runPreview} loading={state === 'loading'} disabled={!target} />
        </View>
      </Card>

      {state === 'loading' && <ListSkeleton height={56} />}
      {state === 'error' && <ErrorState message={error?.message} onRetry={runPreview} />}

      {preview && (
        <Card>
          <Text style={{ fontSize: 14, color: COLORS.ink }}>
            <Text style={{ fontWeight: '700' }}>{preview.fromStore?.name || 'Current outlet'}</Text>
            {' → '}
            <Text style={{ fontWeight: '700' }}>{preview.toStore?.name || 'new outlet'}</Text>
          </Text>
          {(preview.items || []).map((i) => (
            <View key={i.variantId ?? i.productName} style={styles.row}>
              <View style={{ flex: 1 }}>
                <Text style={{ fontSize: 14, fontWeight: '600', color: COLORS.ink }}>{i.productName}{i.variantName ? ` · ${i.variantName}` : ''}</Text>
                <Muted style={{ fontSize: 11 }}>
                  {i.action === 'REPRICED' ? `${money(i.oldUnitPrice)} → ${money(i.newUnitPrice)}` : ''}
                  {i.action === 'QTY_REDUCED' ? `qty ${qty(i.oldQuantity)} → ${qty(i.newQuantity)}` : ''}
                  {i.reason ? ` · ${String(i.reason).replace(/_/g, ' ')}` : ''}
                </Muted>
              </View>
              <Badge tone={ACTION_TONE[i.action] || 'neutral'}>{ACTION_LABEL[i.action] || i.action}</Badge>
            </View>
          ))}
          <View style={[styles.row, { borderTopWidth: 1, borderTopColor: COLORS.line, paddingTop: 8, marginTop: 6 }]}>
            <Muted>Old total</Muted><Text style={{ fontVariant: ['tabular-nums'] }}>{money(preview.totals?.oldGrandTotal)}</Text>
          </View>
          <View style={styles.row}>
            <Text style={{ fontWeight: '700', color: COLORS.ink }}>New total</Text>
            <Text style={{ fontWeight: '800', color: COLORS.ink, fontVariant: ['tabular-nums'] }}>{money(preview.totals?.newGrandTotal)}</Text>
          </View>
          {preview.requiresItemRemoval ? (
            <Muted style={{ marginTop: 6, color: COLORS.warning }}>Some items aren't available at the new outlet — confirming removes them from your cart.</Muted>
          ) : null}
          <View style={{ flexDirection: 'row', gap: 10, marginTop: 12 }}>
            <View style={{ flex: 1 }}><PrimaryButton title={busy ? 'Applying…' : 'Apply changes'} onPress={confirm} loading={busy} /></View>
            <View style={{ flex: 1 }}><SecondaryButton title="Keep cart" onPress={cancel} disabled={busy} /></View>
          </View>
        </Card>
      )}
    </ScrollView>
  );
}

function PressableRow({ label, selected, onPress }) {
  return (
    <Pressable onPress={onPress} style={[styles.opt, selected && { borderColor: COLORS.brand, backgroundColor: COLORS.brandSoft }]}>
      <Text style={{ fontSize: 14, fontWeight: selected ? '700' : '500', color: COLORS.ink }} numberOfLines={1}>{label}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 8, paddingVertical: 6 },
  opt: { borderWidth: 1, borderColor: COLORS.line, borderRadius: 10, padding: 12, marginBottom: 6, backgroundColor: '#fff' },
});
