import React, { useCallback, useEffect, useState } from 'react';
import { FlatList, Pressable, RefreshControl, StyleSheet, Text, View } from 'react-native';
import { useNavigation } from '@react-navigation/native';

import { api } from '../lib/api';
import { useAuth } from '../lib/auth';
import { COLORS, formatDate, money, ORDER_STATUS_LABELS } from '../lib/format';
import { Badge, Card, EmptyState, ErrorState, ListSkeleton, Muted, PrimaryButton } from '../components/ui';

const STATUSES = ['', 'PLACED', 'CONFIRMED', 'PICKING', 'PACKED', 'READY_FOR_DISPATCH', 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED', 'FAILED'];

export default function OrdersScreen() {
  const navigation = useNavigation();
  const { isAuthed, ready } = useAuth();
  const [status, setStatus] = useState('');
  const [items, setItems] = useState(null);
  const [error, setError] = useState(null);
  const [refreshing, setRefreshing] = useState(false);

  const load = useCallback(() => {
    setError(null);
    api('/orders', { params: { status: status || undefined, size: 20 } })
      .then((r) => setItems(r.content || r || []))
      .catch((e) => setError(e));
  }, [status]);
  useEffect(() => { if (ready && isAuthed) load(); }, [ready, isAuthed, load]);
  const onRefresh = async () => { setRefreshing(true); load(); setRefreshing(false); };

  if (!ready) return null;
  if (!isAuthed) {
    return <EmptyState title="Sign in to see your orders" action={<PrimaryButton title="Sign in" onPress={() => navigation.getParent()?.navigate('Login')} />} icon="🧾" />;
  }

  return (
    <FlatList
      data={items || []}
      keyExtractor={(o) => String(o.id || o.orderNumber)}
      contentContainerStyle={{ padding: 14, paddingBottom: 40, gap: 10 }}
      refreshControl={<RefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
      ListHeaderComponent={
        <View style={{ gap: 10, marginBottom: 4 }}>
          <Text style={{ fontSize: 22, fontWeight: '800', color: COLORS.ink }}>My orders</Text>
          <View style={styles.chipRow}>
            {STATUSES.map((s) => (
              <Pressable key={s || 'all'} onPress={() => setStatus(s)} style={[styles.chip, status === s && styles.chipOn]}>
                <Text style={[styles.chipText, status === s && { color: '#fff' }]}>{s ? ORDER_STATUS_LABELS[s] || s : 'All'}</Text>
              </Pressable>
            ))}
          </View>
        </View>
      }
      ListEmptyComponent={
        error ? <ErrorState message={error?.message} onRetry={load} />
          : items == null ? <ListSkeleton height={80} />
          : <EmptyState title="No orders yet" body="Your orders will appear here once you place one." action={<PrimaryButton title="Start shopping" onPress={() => navigation.getParent()?.navigate('Categories')} />} icon="🧾" />
      }
      renderItem={({ item }) => {
        const total = item.totals?.totalAmount ?? item.totals?.grandTotal ?? item.totalAmount ?? item.grandTotal;
        const placed = item.totals?.placedAt || item.placedAt || item.createdAt;
        return (
          <Card onPress={() => navigation.navigate('OrderDetail', { orderNumber: item.orderNumber })}>
            <View style={{ flexDirection: 'row', justifyContent: 'space-between', gap: 8 }}>
              <View style={{ flex: 1 }}>
                <Text style={{ fontWeight: '700', color: COLORS.ink, fontVariant: ['tabular-nums'] }}>{item.orderNumber}</Text>
                <Muted>{formatDate(placed)}{item.store?.name || item.storeName ? ` · ${item.store?.name || item.storeName}` : ''}</Muted>
              </View>
              <View style={{ alignItems: 'flex-end', gap: 4 }}>
                <Text style={{ fontWeight: '800', color: COLORS.ink }}>{money(total)}</Text>
                <Badge tone="brand">{ORDER_STATUS_LABELS[item.status] || (item.status || '').replace(/_/g, ' ')}</Badge>
              </View>
            </View>
          </Card>
        );
      }}
    />
  );
}

const styles = StyleSheet.create({
  chipRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 6 },
  chip: { borderWidth: 1, borderColor: COLORS.line, borderRadius: 999, paddingHorizontal: 10, paddingVertical: 5, backgroundColor: '#fff' },
  chipOn: { backgroundColor: COLORS.brand, borderColor: COLORS.brand },
  chipText: { fontSize: 11, fontWeight: '600', color: COLORS.inkSoft },
});
