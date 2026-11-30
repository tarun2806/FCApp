import React, { useCallback, useEffect, useState } from 'react';
import { FlatList, Pressable, StyleSheet, Text, View } from 'react-native';
import { useNavigation } from '@react-navigation/native';

import { api } from '../lib/api';
import { useAuth } from '../lib/auth';
import { COLORS, formatDateTime } from '../lib/format';
import { Badge, Card, EmptyState, ErrorState, ListSkeleton, Muted, PrimaryButton } from '../components/ui';

export default function NotificationsScreen() {
  const navigation = useNavigation();
  const { isAuthed, ready } = useAuth();
  const [items, setItems] = useState(null);
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [error, setError] = useState(null);

  const load = useCallback(() => {
    setError(null);
    api('/notifications', { params: { unread: unreadOnly ? 'true' : undefined, size: 30 } })
      .then((r) => setItems(r.content || r || []))
      .catch((e) => setError(e));
  }, [unreadOnly]);
  useEffect(() => { if (ready && isAuthed) load(); }, [ready, isAuthed, load]);

  const markRead = async (n) => {
    if (n.readAt || n.read) return;
    try {
      await api(`/notifications/${n.id}/read`, { method: 'POST', body: {} });
      setItems((xs) => (xs || []).map((x) => (x.id === n.id ? { ...x, readAt: new Date().toISOString(), read: true } : x)));
    } catch { /* best effort */ }
  };

  if (!ready) return null;
  if (!isAuthed) {
    return <EmptyState title="Sign in to see notifications" action={<PrimaryButton title="Sign in" onPress={() => navigation.getParent()?.navigate('Login')} />} />;
  }

  const isUnread = (n) => !n.readAt && !n.read;

  return (
    <FlatList
      data={items || []}
      keyExtractor={(n) => String(n.id)}
      contentContainerStyle={{ padding: 14, paddingBottom: 40, gap: 8 }}
      ListHeaderComponent={
        <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginBottom: 4 }}>
          <Text style={{ fontSize: 22, fontWeight: '800', color: COLORS.ink }}>Notifications</Text>
          <Pressable onPress={() => setUnreadOnly(!unreadOnly)} style={[styles.chip, unreadOnly && styles.chipOn]}>
            <Text style={[styles.chipText, unreadOnly && { color: '#fff' }]}>{unreadOnly ? 'Unread only' : 'All'}</Text>
          </Pressable>
        </View>
      }
      ListEmptyComponent={
        error ? <ErrorState message={error?.message} onRetry={load} />
          : items == null ? <ListSkeleton height={64} />
          : <EmptyState title={unreadOnly ? 'No unread notifications' : 'No notifications'} icon="🔔" />
      }
      renderItem={({ item }) => (
        <Pressable onPress={() => markRead(item)}>
          <Card style={isUnread(item) ? { borderColor: COLORS.brand, backgroundColor: COLORS.brandSoft } : {}}>
            <View style={{ flexDirection: 'row', justifyContent: 'space-between', gap: 8 }}>
              <Text style={{ flex: 1, fontWeight: '700', fontSize: 14, color: COLORS.ink }}>{item.title || item.type || 'Notification'}</Text>
              {isUnread(item) ? <Badge tone="brand">New</Badge> : null}
            </View>
            {(item.body || item.message) ? <Muted style={{ marginTop: 4 }}>{item.body || item.message}</Muted> : null}
            <Muted style={{ marginTop: 6, fontSize: 11 }}>{formatDateTime(item.createdAt)}</Muted>
          </Card>
        </Pressable>
      )}
    />
  );
}

const styles = StyleSheet.create({
  chip: { borderWidth: 1, borderColor: COLORS.line, borderRadius: 999, paddingHorizontal: 12, paddingVertical: 6, backgroundColor: '#fff' },
  chipOn: { backgroundColor: COLORS.brand, borderColor: COLORS.brand },
  chipText: { fontSize: 12, fontWeight: '600', color: COLORS.inkSoft },
});
