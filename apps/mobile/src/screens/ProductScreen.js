import React, { useEffect, useState } from 'react';
import { Alert, Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { Image } from 'expo-image';
import { useRoute } from '@react-navigation/native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { api } from '../lib/api';
import { useAuth } from '../lib/auth';
import { useCart } from '../lib/cart';
import { COLORS, money, qty } from '../lib/format';
import { assetUrl, availBadge, Badge, ErrorState, Muted, PrimaryButton, SecondaryButton, Skeleton, Stepper } from '../components/ui';
import { resolveStoreId, useAddToCart } from '../lib/products';
import { buildHighlightRows } from '../lib/productHighlights';

export default function ProductScreen({ navigation }) {
  const route = useRoute();
  const insets = useSafeAreaInsets();
  const { slug } = route.params || {};
  const { location } = useAuth();
  const { cart, setQuantity, refreshContext } = useCart();
  const storeId = cart?.storeId || location?.storeId || null;

  const [product, setProduct] = useState(null);
  const [state, setState] = useState('loading');
  const [error, setError] = useState(null);
  const [variantId, setVariantId] = useState(null);
  const [quantity, setQty] = useState(1);
  const [related, setRelated] = useState([]);
  const [wishlisted, setWishlisted] = useState(false);
  const [inCartQty, setInCartQty] = useState(0);
  const [highlightsExpanded, setHighlightsExpanded] = useState(false);
  const { add, adding } = useAddToCart();

  const load = async () => {
    setState('loading'); setError(null);
    try {
      const sid = await resolveStoreId(storeId, location);
      if (!sid) { setState('error'); setError(new Error('No outlet serves your location. Set your location first.')); return; }
      const p = await api(`/products/${slug}`, { auth: false, params: { storeId: sid } });
      setProduct(p);
      setVariantId(p.variants?.[0]?.variantId ?? null);
      setState('ready');
      if (p.category?.id) {
        api(`/stores/${sid}/products`, { auth: false, params: { categoryId: p.category.id, size: 9 } })
          .then((r) => setRelated((r.content || []).filter((x) => x.slug !== slug).slice(0, 8)))
          .catch(() => {});
      }
    } catch (e) { setError(e); setState('error'); }
  };

  useEffect(() => { load(); }, [slug, storeId]);

  // reflect existing cart qty for selected variant
  useEffect(() => {
    const item = cart?.items?.find((i) => i.variantId === variantId);
    setInCartQty(item ? Number(item.quantity) : 0);
  }, [cart, variantId]);

  const variant = product?.variants?.find((v) => v.variantId === variantId) || product?.variants?.[0];
  const addable = variant && ['IN_STOCK', 'LOW_STOCK'].includes(variant.availabilityStatus);
  const maxQty = variant?.availableQty != null ? Number(variant.availableQty) : undefined;

  const handleAdd = async () => {
    if (!variant) return;
    const ok = await add(variant, quantity, undefined, product?.id);
    if (ok) navigation.getParent()?.navigate('Cart');
  };

  const handleStep = async (q) => {
    if (!variant) return;
    try {
      await setQuantity(variant.variantId, q, {
        productId: product?.id, name: product?.name, unitPrice: variant.unitPrice ?? variant.price,
      });
      await refreshContext();
    } catch (e) { Alert.alert('Error', e.message || 'Could not update cart'); }
  };

  const toggleWishlist = async () => {
    try {
      if (wishlisted) await api(`/wishlist/items/${product.id}`, { method: 'DELETE' });
      else await api('/wishlist', { method: 'POST', body: { productId: product.id } });
      setWishlisted(!wishlisted);
    } catch (e) { Alert.alert('Error', e.message || 'Could not update wishlist'); }
  };

  if (state === 'loading') {
    return <View style={{ padding: 16, gap: 12 }}><Skeleton height={280} /><Skeleton height={24} width="60%" /><Skeleton height={60} /></View>;
  }
  if (state === 'error' || !product) return <View style={{ flex: 1, justifyContent: 'center' }}><ErrorState message={error?.message} onRetry={load} /></View>;

  const img = assetUrl(product.images?.[0]?.url || product.images?.[0]?.imageUrl);
  const mrp = variant?.mrp ?? variant?.compareAtPrice;
  const price = variant?.unitPrice ?? variant?.price;
  const discount = mrp && price && Number(mrp) > Number(price) ? Math.round((1 - Number(price) / Number(mrp)) * 100) : null;

  const detailItems = [
    { label: 'Brand', value: product.brand },
    { label: 'Product Type', value: product.productType || product.category?.name },
    { label: 'Origin', value: product.originCountry },
    { label: 'Dietary', value: product.dietaryPreference },
    { label: 'Shelf Life', value: product.shelfLife },
    { label: 'Storage', value: product.storageType },
  ].filter((x) => x.value != null && String(x.value).trim() !== '');

  const infoSections = [
    { label: 'About the Product', value: product.description },
    { label: 'Ingredients', value: product.ingredients },
    { label: 'Nutritional Information', value: product.nutritionalInfo },
    { label: 'Health Benefits', value: product.healthBenefits },
    { label: 'How to Use', value: product.usageInstructions },
    { label: 'Storage Instructions', value: product.storageInstructions },
    { label: 'Seller', value: product.sellerName },
  ].filter((x) => x.value != null && String(x.value).trim() !== '');

  const highlightRows = buildHighlightRows(product, detailItems.map((d) => d.label));
  const visibleHighlights = highlightsExpanded || highlightRows.length <= 4
    ? highlightRows
    : highlightRows.slice(0, 4);

  return (
    <View style={{ flex: 1, backgroundColor: COLORS.canvas }}>
      <ScrollView contentContainerStyle={{ padding: 16, paddingBottom: 110 }}>
        {img ? <Image source={{ uri: img }} style={styles.img} contentFit="contain" transition={200} cachePolicy="memory-disk" />
          : <View style={[styles.img, styles.imgPlaceholder]}><Ionicons name="leaf-outline" size={64} color={COLORS.brand} /></View>}

        {(product.badgeText || product.brand) && (
          <View style={{ flexDirection: 'row', flexWrap: 'wrap', alignItems: 'center', gap: 8, marginTop: 12 }}>
            {product.badgeText ? <Badge tone="brand">{product.badgeText}</Badge> : null}
            {product.brand ? <Text style={styles.brandLabel}>{product.brand}</Text> : null}
          </View>
        )}
        <Text style={[styles.name, (product.badgeText || product.brand) && { marginTop: 6 }]}>{product.name}</Text>
        {product.nameKn ? <Text style={styles.nameKn}>{product.nameKn}</Text> : null}
        {!!product.description && <Muted style={{ marginTop: 4 }}>{product.description}</Muted>}

        {product.variants?.length > 1 && (
          <View style={{ marginTop: 14 }}>
            <Text style={styles.label}>Choose variant</Text>
            <View style={styles.variantRow}>
              {product.variants.map((v) => (
                <Pressable key={v.variantId} onPress={() => setVariantId(v.variantId)}
                  style={[styles.variantPill, v.variantId === variant?.variantId && styles.variantPillActive]}>
                  <Text style={[styles.variantText, v.variantId === variant?.variantId && { color: COLORS.brand }]}>
                    {v.name}{v.unit ? ` · ${v.unit}` : ''}
                  </Text>
                </Pressable>
              ))}
            </View>
          </View>
        )}

        {variant && (
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8, marginTop: 12 }}>
            {availBadge(variant.availabilityStatus)}
            {variant.availabilityStatus === 'LOW_STOCK' && variant.availableQty != null && (
              <Text style={{ color: COLORS.warning, fontSize: 12 }}>Only {qty(variant.availableQty)} left</Text>
            )}
          </View>
        )}

        <View style={{ flexDirection: 'row', alignItems: 'baseline', gap: 8, marginTop: 10 }}>
          <Text style={styles.price}>{price != null ? money(price) : '—'}</Text>
          {mrp && Number(mrp) > Number(price || 0) && (
            <>
              <Text style={styles.mrp}>{money(mrp)}</Text>
              {discount && <Badge tone="brand">{discount}% off</Badge>}
            </>
          )}
          {variant?.unit && <Muted>per {variant.unit}</Muted>}
        </View>

        <Muted style={{ marginTop: 8 }}>Available at your selected outlet. Prices and stock are outlet-specific.</Muted>

        <View style={{ flexDirection: 'row', gap: 10, marginTop: 16 }}>
          {addable ? (
            <>
              {inCartQty > 0 ? (
                <View style={{ flex: 1 }}>
                  <Stepper value={inCartQty} min={0} max={maxQty} onChange={(q) => handleStep(q)} />
                </View>
              ) : (
                <View style={{ flex: 1 }}>
                  <Stepper value={quantity} min={1} max={maxQty} onChange={setQty} />
                </View>
              )}
              <View style={{ flex: 2 }}>
                <PrimaryButton title={adding ? 'Adding…' : 'Add to Cart'} onPress={handleAdd} loading={adding} />
              </View>
            </>
          ) : (
            <View style={{ flex: 1 }}>
              <SecondaryButton title={variant?.availabilityStatus === 'OUT_OF_STOCK' ? 'Out of Stock' : 'Not available at this outlet'} disabled />
            </View>
          )}
          <Pressable onPress={toggleWishlist} style={styles.wishBtn} accessibilityLabel={wishlisted ? 'Remove from wishlist' : 'Save to wishlist'}>
            <Ionicons name={wishlisted ? 'heart' : 'heart-outline'} size={22} color={wishlisted ? COLORS.danger : COLORS.inkSoft} />
          </Pressable>
        </View>

        {detailItems.length > 0 && (
          <View style={styles.infoCard}>
            <Text style={styles.sectionTitle}>Key Details</Text>
            <View style={styles.detailGrid}>
              {detailItems.map((item) => (
                <View key={item.label} style={styles.detailCell}>
                  <Text style={styles.detailLabel}>{item.label}</Text>
                  <Text style={styles.detailValue}>{item.value}</Text>
                </View>
              ))}
            </View>
          </View>
        )}

        {highlightRows.length > 0 && (
          <View style={styles.infoCard} accessibilityLabel="Product Highlights">
            <Text style={styles.sectionTitle}>Highlights</Text>
            {visibleHighlights.map((row, idx) => (
              <View key={row.label} style={[styles.highlightRow, idx > 0 && styles.infoRowBorder]}>
                <Text style={styles.highlightLabel}>{row.label}</Text>
                <Text style={styles.highlightValue}>{row.value}</Text>
              </View>
            ))}
            {highlightRows.length > 4 && (
              <Pressable
                onPress={() => setHighlightsExpanded((v) => !v)}
                style={styles.expandBtn}
                accessibilityRole="button"
                accessibilityLabel={highlightsExpanded ? 'View fewer highlights' : 'View more highlights'}
              >
                <Text style={styles.expandBtnText}>
                  {highlightsExpanded ? 'View less' : `View more (${highlightRows.length - 4})`}
                </Text>
              </Pressable>
            )}
          </View>
        )}

        {infoSections.length > 0 && (
          <View style={styles.infoCard}>
            <Text style={styles.sectionTitle}>Product Information</Text>
            {infoSections.map((sec, idx) => (
              <View key={sec.label} style={[styles.infoRow, idx > 0 && styles.infoRowBorder]}>
                <Text style={styles.infoLabel}>{sec.label}</Text>
                <Text style={styles.infoValue}>{sec.value}</Text>
              </View>
            ))}
          </View>
        )}

        {related.length > 0 && (
          <View style={{ marginTop: 24 }}>
            <Text style={styles.sectionTitle}>You may also like</Text>
            <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 10, marginTop: 10 }}>
              {related.map((p) => {
                const u = assetUrl(p.imageUrl);
                return (
                  <Pressable key={p.productId || p.id} style={styles.related} onPress={() => navigation.push('Product', { slug: p.slug, productId: p.productId || p.id })}>
                    {u ? <Image source={{ uri: u }} style={styles.relatedImg} contentFit="contain" transition={200} cachePolicy="memory-disk" /> : <View style={[styles.relatedImg, { backgroundColor: COLORS.neutralSoft }]} />}
                    <Text numberOfLines={2} style={styles.relatedName}>{p.name}</Text>
                    <Text style={styles.relatedPrice}>{money(p.variants?.[0]?.unitPrice)}</Text>
                  </Pressable>
                );
              })}
            </View>
          </View>
        )}
      </ScrollView>

      {/* Sticky bottom purchase bar */}
      <View style={[styles.stickyBar, { paddingBottom: Math.max(12, insets.bottom) }]}>
        <View style={{ flex: 1 }}>
          <Text style={styles.stickyPrice}>{price != null ? money(price) : '—'}</Text>
          {variant?.unit ? <Text style={styles.stickyUnit}>per {variant.unit}</Text> : null}
        </View>
        {addable ? (
          inCartQty > 0 ? (
            <Stepper value={inCartQty} min={0} max={maxQty} onChange={(q) => handleStep(q)} />
          ) : (
            <View style={{ minWidth: 160 }}>
              <PrimaryButton title={adding ? 'Adding…' : 'Add to Cart'} onPress={handleAdd} loading={adding} />
            </View>
          )
        ) : (
          <View style={{ minWidth: 160 }}>
            <SecondaryButton title={variant?.availabilityStatus === 'OUT_OF_STOCK' ? 'Out of Stock' : 'Unavailable'} disabled />
          </View>
        )}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  img: { width: '100%', aspectRatio: 1, borderRadius: 14, backgroundColor: COLORS.neutralSoft },
  imgPlaceholder: { alignItems: 'center', justifyContent: 'center' },
  brandLabel: { fontSize: 12, fontWeight: '700', color: COLORS.brand, textTransform: 'uppercase', letterSpacing: 0.6 },
  name: { fontSize: 22, fontWeight: '800', color: COLORS.ink, marginTop: 14 },
  infoCard: { marginTop: 18, backgroundColor: '#fff', borderRadius: 14, borderWidth: 1, borderColor: COLORS.line, padding: 14 },
  detailGrid: { flexDirection: 'row', flexWrap: 'wrap', gap: 8, marginTop: 10 },
  detailCell: { width: '48%', backgroundColor: COLORS.canvas, borderRadius: 10, padding: 10 },
  detailLabel: { fontSize: 10, fontWeight: '700', color: COLORS.muted, textTransform: 'uppercase' },
  detailValue: { fontSize: 13, fontWeight: '600', color: COLORS.ink, marginTop: 2 },
  infoRow: { paddingVertical: 10 },
  infoRowBorder: { borderTopWidth: 1, borderTopColor: COLORS.line },
  infoLabel: { fontSize: 12, fontWeight: '700', color: COLORS.muted },
  infoValue: { fontSize: 13, color: COLORS.inkSoft, marginTop: 3, lineHeight: 19 },
  highlightRow: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'flex-start', gap: 12, paddingVertical: 10 },
  highlightLabel: { flex: 1, fontSize: 12, fontWeight: '600', color: COLORS.muted },
  highlightValue: { flex: 1.5, fontSize: 13, fontWeight: '600', color: COLORS.ink, textAlign: 'right' },
  expandBtn: { marginTop: 6, paddingVertical: 8, borderRadius: 10, borderWidth: 1, borderColor: COLORS.line, backgroundColor: COLORS.canvas, alignItems: 'center' },
  expandBtnText: { fontSize: 12, fontWeight: '700', color: COLORS.brand },
  nameKn: { fontSize: 17, color: COLORS.muted, marginTop: 4 },
  label: { fontSize: 13, fontWeight: '600', color: COLORS.inkSoft, marginBottom: 8 },
  variantRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  variantPill: { borderWidth: 1, borderColor: COLORS.line, borderRadius: 999, paddingHorizontal: 14, paddingVertical: 8, backgroundColor: '#fff' },
  variantPillActive: { borderColor: COLORS.brand, backgroundColor: COLORS.brandSoft },
  variantText: { fontSize: 13, fontWeight: '600', color: COLORS.ink },
  price: { fontSize: 24, fontWeight: '800', color: COLORS.ink },
  mrp: { fontSize: 14, color: COLORS.muted, textDecorationLine: 'line-through' },
  wishBtn: { width: 48, height: 48, borderWidth: 1, borderColor: COLORS.line, borderRadius: 10, alignItems: 'center', justifyContent: 'center', backgroundColor: '#fff' },
  sectionTitle: { fontSize: 16, fontWeight: '700', color: COLORS.ink },
  related: { width: '48%', backgroundColor: '#fff', borderWidth: 1, borderColor: COLORS.line, borderRadius: 12, padding: 8 },
  relatedImg: { width: '100%', aspectRatio: 1, borderRadius: 8, backgroundColor: COLORS.neutralSoft },
  relatedName: { fontSize: 12, fontWeight: '600', color: COLORS.ink, marginTop: 6 },
  relatedPrice: { fontSize: 13, fontWeight: '700', color: COLORS.ink, marginTop: 2 },
  stickyBar: { position: 'absolute', left: 0, right: 0, bottom: 0, flexDirection: 'row', alignItems: 'center', gap: 12, backgroundColor: COLORS.surface, borderTopWidth: 1, borderTopColor: COLORS.line, paddingHorizontal: 16, paddingTop: 10 },
  stickyPrice: { fontSize: 18, fontWeight: '800', color: COLORS.ink, fontVariant: ['tabular-nums'] },
  stickyUnit: { fontSize: 11, color: COLORS.muted },
});
