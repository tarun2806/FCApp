import React, { useCallback, useEffect, useState } from 'react';
import { Alert, FlatList, Pressable, StyleSheet, Text, View } from 'react-native';
import { useNavigation } from '@react-navigation/native';

import { api } from '../lib/api';
import { useAuth } from '../lib/auth';
import { useCart } from '../lib/cart';
import { COLORS, money } from '../lib/format';
import { availBadge, Card, EmptyState, ErrorState, ListSkeleton, Muted, PrimaryButton } from '../components/ui';

export default function WishlistScreen() {
  const navigation = useNavigation();
  const { isAuthed, ready } = useAuth();
  const { addItem, refreshContext, setQuantity } = useCart();
  const [items, setItems] = useState(null);
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(null);

  const load = useCallback(() => {
    setError(null);
    api('/wishlist').then((r) => setItems(r?.content || r || [])).catch((e) => setError(e));
  }, []);
  useEffect(() => { if (ready && isAuthed) load(); }, [ready, isAuthed, load]);

  if (!ready) return null;
  if (!isAuthed) {
    return <EmptyState title="Sign in to see your wishlist" action={<PrimaryButton title="Sign in" onPress={() => navigation.getParent()?.navigate('Login')} />} />;
  }

  const moveToCart = async (item) => {
    if (!item.variantId) { Alert.alert('Unavailable', 'This product has no orderable variant.'); return; }
    setBusy(item.id);
    try {
      await setQuantity(item.variantId, 1, { productId: item.productId, name: item.productName, unitPrice: item.unitPrice });
      await refreshContext();
      await api(`/wishlist/items/${item.productId}`, { method: 'DELETE' });
      setItems((xs) => (xs || []).filter((x) => x.id !== item.id));
    } catch (e) { Alert.alert('Error', e.message); }
    finally { setBusy(null); }
  };

  const remove = async (item) => {
    try { await api(`/wishlist/items/${item.productId}`, { method: 'DELETE' }); setItems((xs) => (xs || []).filter((x) => x.id !== item.id)); }
    catch (e) { Alert.alert('Error', e.message); }
  };

  return (
    <FlatList
      data={items || []}
      keyExtractor={(i) => String(i.id)}
      contentContainerStyle={{ padding: 14, paddingBottom: 40, gap: 10 }}
      ListHeaderComponent={<H1Safe />}
      ListEmptyComponent={
        error ? <ErrorState message={error?.message} onRetry={load} />
          : items == null ? <ListSkeleton height={110} />
          : <EmptyState title="Your wishlist is empty" body="Tap the heart on any product to save it here." action={<PrimaryButton title="Browse products" onPress={() => navigation.getParent()?.navigate('Categories')} />} />
      }
      renderItem={({ item }) => (
        <Card onPress={() => navigation.navigate('Product', { slug: item.productSlug })}>
          <View style={{ flexDirection: 'row', gap: 12 }}>
            <View style={styles.thumb}><Text style={{ fontSize: 28 }}>🥬</Text></View>
            <View style={{ flex: 1 }}>
              <Text style={{ fontWeight: '700', color: COLORS.ink }} numberOfLines={2}>{item.productName}</Text>
              <Muted>{item.variantName || ''}</Muted>
              <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginTop: 6 }}>
                <Text style={{ fontWeight: '800', color: COLORS.ink }}>{money(item.unitPrice)}</Text>
                {availBadge(item.availabilityStatus)}
              </View>
              <View style={{ flexDirection: 'row', gap: 8, marginTop: 8 }}>
                {item.variantId && ['IN_STOCK', 'LOW_STOCK'].includes(item.availabilityStatus) ? (
                  <Pressable style={styles.miniBtn} disabled={busy === item.id} onPress={() => moveToCart(item)}>
                    <Text style={styles.miniBtnText}>{busy === item.id ? '…' : 'Move to cart'}</Text>
                  </Pressable>
                ) : <View style={{ flex: 1 }} />}
                <Pressable style={[styles.miniBtn, { borderColor: COLORS.danger }]} onPress={() => remove(item)}>
                  <Text style={[styles.miniBtnText, { color: COLORS.danger }]}>Remove</Text>
                </Pressable>
              </View>
            </View>
          </View>
        </Card>
      )}
    />
  );
}

function H1Safe() {
  return <Text style={{ fontSize: 22, fontWeight: '800', color: COLORS.ink, marginBottom: 4 }}>Wishlist</Text>;
}

const styles = StyleSheet.create({
  thumb: { width: 64, height: 64, borderRadius: 10, backgroundColor: COLORS.brandSoft, alignItems: 'center', justifyContent: 'center' },
  miniBtn: { flex: 1, borderWidth: 1, borderColor: COLORS.brand, borderRadius: 8, paddingVertical: 8, alignItems: 'center' },
  miniBtnText: { fontSize: 12, fontWeight: '700', color: COLORS.brand },
});
