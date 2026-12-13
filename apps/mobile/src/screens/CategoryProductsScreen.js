import React, { useEffect, useMemo, useState } from 'react';
import { FlatList, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { useRoute } from '@react-navigation/native';

import { COLORS } from '../lib/format';
import { EmptyState, ErrorState, Muted, ProductCard, Skeleton } from '../components/ui';
import { useAddToCart, useOutletProducts } from '../lib/products';

const SORTS = [['name', 'Name'], ['price,asc', 'Price ↑'], ['price,desc', 'Price ↓']];
const AVAILS = [['', 'All'], ['IN_STOCK', 'In stock'], ['LOW_STOCK', 'Low stock']];

export default function CategoryProductsScreen({ navigation }) {
  const route = useRoute();
  const { categoryId, slug, title, q } = route.params || {};
  const [sort, setSort] = useState('name');
  const [availability, setAvailability] = useState('');
  const [page, setPage] = useState(0);
  const [all, setAll] = useState([]);

  const [search, setSearch] = useState(q || '');
  const [submittedQ, setSubmittedQ] = useState(q || '');

  const params = useMemo(() => ({
    categoryId, q: submittedQ || undefined, sort,
    availability: availability || undefined,
    page, size: 24,
  }), [categoryId, submittedQ, sort, availability, page]);

  const { products, state, total, storeId, error, retry } = useOutletProducts(params, categoryId !== undefined || !!submittedQ);

  useEffect(() => { setAll([]); setPage(0); }, [categoryId, q, sort, availability]);
  useEffect(() => {
    setAll((prev) => {
      const map = new Map(prev.map((p) => [p.productId || p.id, p]));
      products.forEach((p) => map.set(p.productId || p.id, p));
      return [...map.values()];
    });
  }, [products]);

  return (
    <View style={styles.screen}>
      <View style={styles.head}>
        <Text style={styles.h1}>{title || 'Products'}</Text>
        <Muted>{total} items{storeId ? '' : ''}</Muted>
        <View style={{ flexDirection: 'row', gap: 8, marginTop: 10 }}>
          <TextInput style={[styles.search, { flex: 1 }]} placeholder="Search in category…" value={search} onChangeText={setSearch}
            onSubmitEditing={() => setSubmittedQ(search.trim())} returnKeyType="search" />
        </View>
        <View style={{ flexDirection: 'row', gap: 8, marginTop: 10, flexWrap: 'wrap' }}>
          {AVAILS.map(([v, l]) => (
            <Pressable key={v} onPress={() => setAvailability(v)} style={[styles.chip, availability === v && styles.chipActive]}>
              <Text style={[styles.chipText, availability === v && { color: '#fff' }]}>{l}</Text>
            </Pressable>
          ))}
          {SORTS.map(([v, l]) => (
            <Pressable key={v} onPress={() => setSort(v)} style={[styles.chip, sort === v && styles.chipActive]}>
              <Text style={[styles.chipText, sort === v && { color: '#fff' }]}>{l}</Text>
            </Pressable>
          ))}
        </View>
      </View>

      <FlatList
        style={styles.flex}
        data={state === 'ready' ? all : []}
        keyboardShouldPersistTaps="handled"
        keyExtractor={(p) => String(p.productId || p.id)}
        numColumns={2}
        columnWrapperStyle={{ gap: 10 }}
        contentContainerStyle={styles.list}
        onEndReached={() => { if (state === 'ready' && all.length < total) setPage((p) => p + 1); }}
        onEndReachedThreshold={0.5}
        ListEmptyComponent={
          state === 'loading' ? <View style={{ gap: 10 }}>{[0, 1, 2, 3].map((i) => <Skeleton key={i} height={180} />)}</View>
          : state === 'error' ? <ErrorState message={error?.message} onRetry={retry} />
          : <EmptyState title="No products match" body="Try clearing filters or a different category." />
        }
        renderItem={({ item: p }) => (
          <View style={{ flex: 1 }}>
            <ProductCard product={p} onPress={() => navigation.navigate('Product', { slug: p.slug, productId: p.productId || p.id })} />
          </View>
        )}
        ItemSeparatorComponent={() => <View style={{ height: 10 }} />}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: COLORS.canvas },
  head: { padding: 14, paddingBottom: 6 },
  h1: { fontSize: 20, fontWeight: '800', color: COLORS.ink },
  search: { borderWidth: 1, borderColor: COLORS.line, borderRadius: 10, paddingHorizontal: 12, paddingVertical: 9, fontSize: 14, backgroundColor: '#fff', color: COLORS.ink },
  chip: { borderWidth: 1, borderColor: COLORS.line, borderRadius: 999, paddingHorizontal: 12, paddingVertical: 6, backgroundColor: '#fff' },
  chipActive: { backgroundColor: COLORS.brand, borderColor: COLORS.brand },
  chipText: { fontSize: 12, fontWeight: '600', color: COLORS.inkSoft },
  list: { padding: 14, paddingTop: 8, paddingBottom: 30 },
});
