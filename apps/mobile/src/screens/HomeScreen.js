import React, { useCallback, useEffect, useState } from 'react';
import { FlatList, Image, Pressable, RefreshControl, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { useNavigation } from '@react-navigation/native';

import { api } from '../lib/api';
import { useAuth } from '../lib/auth';
import { COLORS } from '../lib/format';
import { resolveStoreId } from '../lib/products';
import { EmptyState, ErrorState, H2, ProductCard, ProductImage, Skeleton } from '../components/ui';
import BrandWordmark from '../components/BrandWordmark';

const CATEGORY_EMOJI = {
  fruits: '🍎', vegetables: '🥦', flowers: '🌸', sprouts: '🌱',
  'masala-items': '🧂', masala: '🧂', 'leafy-vegetables': '🥬', 'dairy-products': '🥛',
};

export default function HomeScreen() {
  const navigation = useNavigation();
  const { location } = useAuth();
  const [categories, setCategories] = useState([]);
  const [products, setProducts] = useState(null);
  const [rails, setRails] = useState([]);
  const [banners, setBanners] = useState([]);
  const [storeId, setStoreId] = useState(null);
  const [storeName, setStoreName] = useState(null);
  const [error, setError] = useState(null);
  const [q, setQ] = useState('');
  const [refreshing, setRefreshing] = useState(false);

  const load = useCallback(async () => {
    setError(null);
    try {
      const sid = await resolveStoreId(location?.storeId, location);
      if (!sid) { setProducts([]); return; }
      setStoreId(sid);
      const [cats, prods] = await Promise.all([
        api('/categories', { auth: false }).catch(() => ({ content: [] })),
        api(`/stores/${sid}/products`, { auth: false, params: { size: 20, sort: 'name', availability: 'IN_STOCK' } }),
      ]);
      // GET /categories returns a bare array (category tree), not a page.
      const catList = (Array.isArray(cats) ? cats : (cats.content || [])).slice(0, 8);
      setCategories(catList);
      setProducts(prods.content || []);
      api('/banners', { auth: false }).then((r) => setBanners(Array.isArray(r) ? r : (r?.content || []))).catch(() => {});
      const railData = await Promise.all(catList.slice(0, 3).map(async (c) => {
        try {
          const r = await api(`/stores/${sid}/products`, { auth: false, params: { categoryId: c.id, size: 10, sort: 'name', availability: 'IN_STOCK' } });
          return { ...c, items: r.content || [] };
        } catch { return { ...c, items: [] }; }
      }));
      setRails(railData.filter((r) => r.items.length > 0));
      if (location?.outletName) setStoreName(location.outletName);
    } catch (e) { setError(e); setProducts([]); }
  }, [location?.storeId, location?.outletName]);

  useEffect(() => { load(); }, [load]);
  const onRefresh = async () => { setRefreshing(true); await load(); setRefreshing(false); };

  const submitSearch = () => {
    const query = q.trim();
    navigation.navigate('CategoryProducts', { title: query ? `Search: ${query}` : 'All products', q: query || undefined, categoryId: undefined });
  };

  return (
    <FlatList
      data={products || []}
      keyExtractor={(p) => String(p.productId || p.id)}
      numColumns={2}
      columnWrapperStyle={{ gap: 10 }}
      contentContainerStyle={{ padding: 14, paddingBottom: 32, gap: 10 }}
      keyboardShouldPersistTaps="handled"
      refreshControl={<RefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
      ListHeaderComponent={
        <View style={{ gap: 12, marginBottom: 4 }}>
          <View style={styles.brandBar}>
            <Image source={require('../../assets/app-icon.png')} style={styles.brandLogo} resizeMode="contain" />
            <BrandWordmark compact />
          </View>
          <View style={styles.hero}>
            <Text style={styles.kicker}>Local outlet produce</Text>
            <Text style={styles.heroTitle}>Fresh from Farmers to Your Home</Text>
            <Text style={styles.heroSub}>{storeName ? `Fruits, vegetables and essentials fulfilled from ${storeName}.` : 'Fruits, vegetables, dairy and essentials fulfilled from local outlets.'}</Text>
            <Pressable style={styles.heroBtn} onPress={() => navigation.navigate('Location')}>
              <Text style={styles.heroBtnText}>{location?.label ? `Delivering to ${location.label}` : 'Set delivery location'}</Text>
            </Pressable>
          </View>
          <View style={styles.searchRow}>
            <TextInput style={styles.searchInput} placeholder="Search vegetables, fruits…" placeholderTextColor={COLORS.muted}
              value={q} onChangeText={setQ} onSubmitEditing={submitSearch} returnKeyType="search" />
            <Pressable style={styles.searchBtn} onPress={submitSearch}><Text style={{ color: '#fff', fontWeight: '700' }}>Go</Text></Pressable>
          </View>
          {categories.length > 0 && (
            <View>
              <H2>Shop by category</H2>
              <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.catRow}>
                {categories.map((c) => (
                  <Pressable key={c.id} style={styles.catChip} onPress={() => navigation.navigate('CategoryProducts', { categoryId: c.id, title: c.name, storeId })}>
                    <View style={styles.catIcon}><Text style={{ fontSize: 22 }}>{CATEGORY_EMOJI[c.slug] || '🥬'}</Text></View>
                    <Text style={styles.catName} numberOfLines={2}>{c.name}</Text>
                  </Pressable>
                ))}
              </ScrollView>
            </View>
          )}
          {banners.length > 0 && (
            <FlatList
              horizontal
              data={banners.filter((b) => b && (b.title || b.imageUrl))}
              keyExtractor={(b, i) => String(b.id || i)}
              showsHorizontalScrollIndicator={false}
              snapToInterval={280}
              decelerationRate="fast"
              contentContainerStyle={{ gap: 10, paddingRight: 14 }}
              renderItem={({ item: b }) => (
                <Pressable
                  style={[styles.banner, b.imageUrl ? { overflow: 'hidden' } : null]}
                  onPress={b.linkUrl ? () => navigation.navigate('CategoryProducts', { title: b.title || 'Offers', q: undefined }) : undefined}>
                  {b.imageUrl ? <ProductImage url={b.imageUrl} style={{ width: '100%', height: '100%', borderRadius: 12 }} /> : null}
                  <View style={{ position: 'absolute', left: 12, right: 12, top: 12 }}>
                    {b.title ? <Text style={styles.bannerTitle}>{b.title}</Text> : null}
                    {b.subtitle ? <Text style={styles.bannerSub} numberOfLines={2}>{b.subtitle}</Text> : null}
                    {b.ctaText ? <View style={styles.bannerCta}><Text style={styles.bannerCtaText}>{b.ctaText}</Text></View> : null}
                  </View>
                </Pressable>
              )}
            />
          )}
          {rails.map((r) => (
            <View key={r.id}>
              <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' }}>
                <H2>{r.name}</H2>
                <Pressable onPress={() => navigation.navigate('CategoryProducts', { categoryId: r.id, title: r.name, storeId })}>
                  <Text style={{ color: COLORS.brand, fontWeight: '700', fontSize: 13 }}>See all</Text>
                </Pressable>
              </View>
              <FlatList
                horizontal
                data={r.items}
                keyExtractor={(p) => String(p.productId || p.id)}
                showsHorizontalScrollIndicator={false}
                contentContainerStyle={{ gap: 10, paddingRight: 14 }}
                renderItem={({ item }) => (
                  <View style={{ width: 160 }}>
                    <ProductCard product={{ ...item, storeId }} onPress={() => navigation.navigate('Product', { slug: item.slug, productId: item.productId || item.id })} />
                  </View>
                )}
              />
            </View>
          ))}
          <H2>{storeName ? `Fresh today at ${storeName}` : 'Fresh today'}</H2>
        </View>
      }
      ListEmptyComponent={
        error ? <ErrorState message={error?.message} onRetry={load} />
          : products == null ? <View style={{ gap: 10 }}><Skeleton height={160} /><Skeleton height={160} /></View>
          : <EmptyState title="We're setting up your area" body="No products are available right now." icon="🌱" />
      }
      renderItem={({ item }) => (
        <View style={{ flex: 1 }}>
          <ProductCard product={{ ...item, storeId }} onPress={() => navigation.navigate('Product', { slug: item.slug, productId: item.productId || item.id })} />
        </View>
      )}
    />
  );
}

const styles = StyleSheet.create({
  brandBar: { flexDirection: 'row', alignItems: 'center', gap: 10, paddingVertical: 4 },
  brandLogo: { width: 42, height: 36, borderRadius: 8 },
  hero: { backgroundColor: '#eef7ec', borderRadius: 20, padding: 18, gap: 8, borderWidth: 1, borderColor: 'rgba(20,32,26,0.06)' },
  kicker: { alignSelf: 'flex-start', overflow: 'hidden', backgroundColor: 'rgba(255,255,255,0.8)', color: COLORS.brand, fontSize: 11, fontWeight: '700', letterSpacing: 0.6, textTransform: 'uppercase', paddingHorizontal: 10, paddingVertical: 4, borderRadius: 999 },
  heroTitle: { color: COLORS.ink, fontSize: 26, fontWeight: '800', letterSpacing: -0.4, lineHeight: 30 },
  heroSub: { color: COLORS.inkSoft, fontSize: 14, lineHeight: 20 },
  heroBtn: { marginTop: 4, alignSelf: 'flex-start', backgroundColor: COLORS.brand, borderRadius: 999, paddingHorizontal: 16, paddingVertical: 12 },
  heroBtnText: { color: '#fff', fontWeight: '700', fontSize: 13 },
  searchRow: { flexDirection: 'row', gap: 8 },
  searchInput: { flex: 1, height: 46, borderRadius: 999, borderWidth: 1, borderColor: COLORS.line, backgroundColor: '#fff', paddingHorizontal: 16, fontSize: 14 },
  searchBtn: { height: 46, paddingHorizontal: 18, borderRadius: 999, backgroundColor: COLORS.brand, alignItems: 'center', justifyContent: 'center' },
  catRow: { gap: 10, paddingRight: 4 },
  catChip: { width: 96, alignItems: 'center', backgroundColor: '#fff', borderWidth: 1, borderColor: 'rgba(20,32,26,0.06)', borderRadius: 16, paddingVertical: 12, paddingHorizontal: 8 },
  catIcon: { width: 48, height: 48, borderRadius: 16, backgroundColor: COLORS.brandSoft, alignItems: 'center', justifyContent: 'center', marginBottom: 8 },
  banner: { width: 280, height: 96, borderRadius: 12, backgroundColor: COLORS.brand, justifyContent: 'flex-start' },
  bannerTitle: { color: '#fff', fontSize: 15, fontWeight: '800' },
  bannerSub: { color: 'rgba(255,255,255,0.85)', fontSize: 11, marginTop: 2 },
  bannerCta: { marginTop: 6, alignSelf: 'flex-start', backgroundColor: '#fff', borderRadius: 6, paddingHorizontal: 10, paddingVertical: 4 },
  bannerCtaText: { color: COLORS.brand, fontWeight: '700', fontSize: 11 },
  catName: { fontSize: 12, fontWeight: '700', color: COLORS.ink, textAlign: 'center' },
});
