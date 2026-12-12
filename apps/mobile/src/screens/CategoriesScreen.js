import React, { useCallback, useEffect, useState } from 'react';
import { FlatList, Pressable, RefreshControl, StyleSheet, Text, View } from 'react-native';
import { useNavigation } from '@react-navigation/native';

import { api } from '../lib/api';
import { COLORS } from '../lib/format';
import { Card, EmptyState, ErrorState, Muted, Skeleton } from '../components/ui';

const CATEGORY_EMOJI = {
  fruits: '🍎', vegetables: '🥦', flowers: '🌸', sprouts: '🌱',
  'masala-items': '🧂', 'masala': '🧂', 'leafy-vegetables': '🥬', 'dairy-products': '🥛',
};

export default function CategoriesScreen() {
  const navigation = useNavigation();
  const [categories, setCategories] = useState(null);
  const [error, setError] = useState(null);
  const [refreshing, setRefreshing] = useState(false);

  const load = useCallback(() => {
    setError(null);
    api('/categories', { auth: false })
      .then((r) => setCategories(r.content || r || []))
      .catch((e) => { setError(e); setCategories([]); });
  }, []);

  useEffect(load, [load]);
  const onRefresh = async () => { setRefreshing(true); await new Promise((r) => setTimeout(r, 400)); load(); setRefreshing(false); };

  return (
    <FlatList
      data={categories || []}
      keyExtractor={(c) => String(c.id)}
      numColumns={2}
      columnWrapperStyle={{ gap: 10 }}
      contentContainerStyle={{ padding: 14, paddingBottom: 32, gap: 10 }}
      refreshControl={<RefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
      ListHeaderComponent={<Text style={styles.title}>Categories</Text>}
      ListEmptyComponent={
        error ? <ErrorState message={error?.message} onRetry={load} />
          : categories == null ? <View style={{ gap: 10 }}><Skeleton height={90} /><Skeleton height={90} /></View>
          : <EmptyState title="No categories" />
      }
      renderItem={({ item }) => (
        <Pressable style={({ pressed }) => [styles.tile, pressed && { opacity: 0.85 }]}
          onPress={() => navigation.navigate('CategoryProducts', { categoryId: item.id, title: item.name })}>
          <Text style={{ fontSize: 30 }}>{CATEGORY_EMOJI[item.slug] || '🥬'}</Text>
          <Text style={styles.name} numberOfLines={2}>{item.name}</Text>
          {item.children?.length > 0 && (
            <View style={{ flexDirection: 'row', flexWrap: 'wrap', justifyContent: 'center', gap: 4, marginTop: 2 }}>
              {item.children.slice(0, 4).map((s) => (
                <Pressable key={s.id} onPress={() => navigation.navigate('CategoryProducts', { categoryId: s.id, title: s.name })}>
                  <Text style={styles.childChip}>{s.name}</Text>
                </Pressable>
              ))}
            </View>
          )}
        </Pressable>
      )}
    />
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 22, fontWeight: '800', color: COLORS.ink, marginBottom: 4 },
  tile: {
    flex: 1, backgroundColor: '#fff', borderRadius: 12, borderWidth: 1, borderColor: COLORS.line,
    alignItems: 'center', paddingVertical: 18, paddingHorizontal: 8, gap: 6,
  },
  name: { fontSize: 13, fontWeight: '600', color: COLORS.ink, textAlign: 'center' },
  childChip: {
    fontSize: 11, color: COLORS.brand, backgroundColor: COLORS.brandSoft || '#eef7f0',
    borderRadius: 999, paddingHorizontal: 8, paddingVertical: 3, overflow: 'hidden',
  },
});
