import React from 'react';
import { useCart } from '../lib/cart';
import { useAddToCart } from '../lib/products';
import { ActivityIndicator, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { Image as ExpoImage } from 'expo-image';
import { SafeAreaView } from 'react-native-safe-area-context';
import { Ionicons } from '@expo/vector-icons';

import { API_BASE_URL } from '../constants/config';
import { MOTION, RADII, SHADOWS, SPACING, TOUCH_TARGET } from '../constants/theme';
import { AVAILABILITY_LABELS, COLORS, money, qty } from '../lib/format';

export function assetUrl(u) {
  if (!u) return null;
  if (/^https?:\/\//i.test(u)) return u;
  if (u.startsWith('/')) {
    try { return `${new URL(API_BASE_URL, 'http://localhost').origin}${u}`; } catch { return u; }
  }
  return u;
}

export function Screen({ children, scroll = true, refreshing, onRefresh, style, contentStyle }) {
  if (!scroll) {
    return <View style={[styles.screen, style]}>{children}</View>;
  }
  return (
    <ScrollView style={[styles.screen, style]} contentContainerStyle={[styles.content, contentStyle]}
      refreshControl={onRefresh ? <RefreshControl refreshing={!!refreshing} onRefresh={onRefresh} /> : undefined}>
      {children}
    </ScrollView>
  );
}
// RefreshControl imported lazily to keep imports tidy
import { RefreshControl } from 'react-native';

export function Card({ children, style, onPress }) {
  const cls = [styles.card, style];
  if (onPress) {
    return <Pressable onPress={onPress} style={({ pressed }) => [...cls, pressed && { opacity: 0.85 }]}>{children}</Pressable>;
  }
  return <View style={cls}>{children}</View>;
}

export function H1({ children, style }) {
  return <Text style={[styles.h1, style]}>{children}</Text>;
}
export function H2({ children, style }) {
  return <Text style={[styles.h2, style]}>{children}</Text>;
}
export function Muted({ children, style }) {
  return <Text style={[styles.muted, style]}>{children}</Text>;
}

const BADGE_TONES = {
  brand: { bg: COLORS.brandSoft, fg: COLORS.brand },
  success: { bg: COLORS.successSoft, fg: COLORS.success },
  warning: { bg: COLORS.warningSoft, fg: COLORS.warning },
  danger: { bg: COLORS.dangerSoft, fg: COLORS.danger },
  info: { bg: COLORS.infoSoft, fg: COLORS.info },
  neutral: { bg: COLORS.neutralSoft, fg: COLORS.neutral },
};

export function Badge({ tone = 'neutral', children, style }) {
  const t = BADGE_TONES[tone] || BADGE_TONES.neutral;
  return <View style={[styles.badge, { backgroundColor: t.bg }, style]}><Text style={[styles.badgeText, { color: t.fg }]}>{children}</Text></View>;
}

const AVAIL_TONE = { IN_STOCK: 'success', LOW_STOCK: 'warning', OUT_OF_STOCK: 'danger', NOT_OFFERED: 'neutral', INACTIVE: 'neutral' };

export function availBadge(status) {
  const s = status || 'INACTIVE';
  return <Badge tone={AVAIL_TONE[s] || 'neutral'}>{AVAILABILITY_LABELS[s] || s}</Badge>;
}

export function ProductImage({ url, style, emoji = '📦' }) {
  const src = assetUrl(url);
  if (!src) {
    return <View style={[styles.productImage, styles.productImageEmpty, style]}><Text style={{ fontSize: 40 }}>{emoji}</Text></View>;
  }
  return <ExpoImage source={{ uri: src }} style={[styles.productImage, style]} contentFit="contain" transition={200} cachePolicy="memory-disk" />;
}

export function ProductCard({ product, onPress, style }) {
  const first = product.variants?.[0];
  const price = first?.unitPrice ?? first?.price;
  const mrp = first?.mrp;
  const status = first?.availabilityStatus || 'INACTIVE';
  const out = !['IN_STOCK', 'LOW_STOCK'].includes(status);
  const discount = mrp && price && Number(mrp) > Number(price) ? Math.round((1 - Number(price) / Number(mrp)) * 100) : null;
  const { cart, setQuantity } = useCart();
  const { add, adding } = useAddToCart();
  const cartQty = cart?.items?.find((i) => String(i.variantId) === String(first?.variantId))?.quantity || 0;
  const canBuy = !out && first?.variantId != null;
  return (
    <Pressable onPress={onPress} style={({ pressed }) => [styles.productCard, pressed && { opacity: 0.85 }, style]}>
      <View>
        <ProductImage url={product.imageUrl} style={styles.productCardImage} />
        {discount ? <View style={styles.discount}><Text style={styles.discountText}>{discount}% off</Text></View> : null}
      </View>
      <View style={styles.productCardBody}>
        <Text numberOfLines={2} style={styles.productCardName}>{product.name}</Text>
        {product.nameKn ? <Text numberOfLines={1} style={styles.productCardUnit}>{product.nameKn}</Text> : null}
        <Text style={styles.productCardUnit}>{[first?.name, first?.unit].filter(Boolean).join(' · ')}</Text>
        <View style={styles.productCardRow}>
          <Text style={styles.productCardPrice}>{money(price)}</Text>
          {out ? availBadge(status) : null}
        </View>
        {canBuy && (
          <View style={{ marginTop: 6 }} onStartShouldSetResponder={() => true}>
            {cartQty > 0 ? (
              <Stepper
                value={cartQty}
                onChange={(q) => setQuantity(first.variantId, q, { productId: product.productId, name: product.name, unitPrice: price })}
              />
            ) : (
              <Pressable
                onPress={() => add({ ...first, productId: product.productId, productName: product.name })}
                disabled={adding === first.variantId}
                style={({ pressed }) => [styles.addBtn, pressed && { opacity: 0.8 }]}>
                {adding === first.variantId
                  ? <ActivityIndicator size="small" color="#fff" />
                  : <Text style={styles.addBtnText}>Add</Text>}
              </Pressable>
            )}
          </View>
        )}
      </View>
    </Pressable>
  );
}

export function Stepper({ value, onChange, min = 0, max, disabled }) {
  const dec = () => onChange(Math.max(min, (Number(value) || 0) - 1));
  const inc = () => onChange(max == null ? (Number(value) || 0) + 1 : Math.min(max, (Number(value) || 0) + 1));
  return (
    <View style={[styles.stepper, disabled && { opacity: 0.6 }]}>
      <Pressable onPress={dec} disabled={disabled || Number(value) <= min} style={({ pressed }) => [styles.stepBtn, pressed && { opacity: 0.6 }]}>
        <Text style={styles.stepBtnText}>−</Text>
      </Pressable>
      <Text style={styles.stepValue}>{qty(value)}</Text>
      <Pressable onPress={inc} disabled={disabled || (max != null && Number(value) >= max)} style={({ pressed }) => [styles.stepBtn, pressed && { opacity: 0.6 }]}>
        <Text style={styles.stepBtnText}>+</Text>
      </Pressable>
    </View>
  );
}

export function PrimaryButton({ title, onPress, loading, disabled, style, ...rest }) {
  return (
    <Pressable onPress={onPress} disabled={disabled || loading}
      style={({ pressed }) => [styles.btnPrimary, (disabled || loading) && { opacity: 0.5 }, pressed && { opacity: 0.8 }, style]}
      accessibilityRole="button" {...rest}>
      {loading ? <ActivityIndicator color="#fff" size="small" /> : <Text style={styles.btnPrimaryText}>{title}</Text>}
    </Pressable>
  );
}

export function SecondaryButton({ title, onPress, loading, disabled, style, ...rest }) {
  return (
    <Pressable onPress={onPress} disabled={disabled || loading}
      style={({ pressed }) => [styles.btnSecondary, (disabled || loading) && { opacity: 0.5 }, pressed && { opacity: 0.8 }, style]}
      accessibilityRole="button" {...rest}>
      {loading ? <ActivityIndicator color={COLORS.inkSoft} size="small" /> : <Text style={styles.btnSecondaryText}>{title}</Text>}
    </Pressable>
  );
}

export function Field({ label, hint, children, style }) {
  return (
    <View style={[{ marginBottom: 12 }, style]}>
      {label ? <Text style={styles.fieldLabel}>{label}</Text> : null}
      {children}
      {hint ? <Text style={styles.fieldHint}>{hint}</Text> : null}
    </View>
  );
}

export function Input({ style, ...rest }) {
  return <TextInput placeholderTextColor={COLORS.muted} style={[styles.input, style]} {...rest} />;
}

export function EmptyState({ title, body, action, icon, iconName = 'basket-outline' }) {
  return (
    <View style={styles.empty}>
      {icon ? <Text style={{ fontSize: 44 }}>{icon}</Text> : <Ionicons name={iconName} size={42} color={COLORS.brand} />}
      <Text style={styles.emptyTitle}>{title}</Text>
      {body ? <Muted style={{ textAlign: 'center' }}>{body}</Muted> : null}
      {action ? <View style={{ marginTop: 12, alignSelf: 'stretch' }}>{action}</View> : null}
    </View>
  );
}

export function ErrorState({ message, onRetry }) {
  const safeMsg = message && !/^HTTP \d+$/.test(message) ? message : 'Please try again.';
  return (
    <View style={styles.empty}>
      <Ionicons name="alert-circle-outline" size={40} color={COLORS.danger} />
      <Text style={styles.emptyTitle}>Something went wrong</Text>
      <Muted style={{ textAlign: 'center' }}>{safeMsg}</Muted>
      {onRetry ? <View style={{ marginTop: 12, alignSelf: 'stretch' }}><SecondaryButton title="Try again" onPress={onRetry} /></View> : null}
    </View>
  );
}

export function Skeleton({ height = 16, width = '100%', style }) {
  return <View style={[{ height, width, borderRadius: 8, backgroundColor: COLORS.line, opacity: 0.6 }, style]} />;
}

export function ListSkeleton({ count = 4, height = 72 }) {
  return (
    <View style={{ gap: 10 }}>
      {Array.from({ length: count }).map((_, i) => <Skeleton key={i} height={height} />)}
    </View>
  );
}

export function Divider({ style }) {
  return <View style={[{ height: 1, backgroundColor: COLORS.line, marginVertical: 10 }, style]} />;
}

const styles = StyleSheet.create({
  addBtn: { backgroundColor: COLORS.brand, borderRadius: RADII.pill, alignItems: 'center', justifyContent: 'center', paddingVertical: 8, minHeight: 38 },
  addBtnText: { color: COLORS.surface, fontWeight: '700', fontSize: 13 },
  screen: { flex: 1, backgroundColor: COLORS.canvas },
  content: { padding: SPACING.base, paddingBottom: SPACING.xxl },
  card: { backgroundColor: COLORS.surface, borderRadius: RADII.md, borderWidth: 1, borderColor: COLORS.line, padding: 14, ...SHADOWS.card },
  h1: { fontSize: 22, fontWeight: '800', color: COLORS.ink, letterSpacing: -0.3 },
  h2: { fontSize: 17, fontWeight: '700', color: COLORS.ink, marginBottom: SPACING.sm, letterSpacing: -0.2 },
  muted: { fontSize: 13, color: COLORS.inkSoft },
  badge: { borderRadius: RADII.pill, paddingHorizontal: 8, paddingVertical: 3, alignSelf: 'flex-start' },
  badgeText: { fontSize: 11, fontWeight: '700' },
  productImage: { width: '100%', aspectRatio: 1, backgroundColor: COLORS.brandSoft },
  productImageEmpty: { alignItems: 'center', justifyContent: 'center' },
  productCard: { flex: 1, backgroundColor: COLORS.surface, borderRadius: RADII.lg, borderWidth: 1, borderColor: COLORS.line, overflow: 'hidden', ...SHADOWS.card },
  productCardImage: { width: '100%', aspectRatio: 1 },
  discount: { position: 'absolute', top: SPACING.sm, left: SPACING.sm, backgroundColor: COLORS.accent, borderRadius: RADII.pill, paddingHorizontal: 8, paddingVertical: 2 },
  discountText: { color: COLORS.surface, fontSize: 10, fontWeight: '800' },
  productCardBody: { padding: 10 },
  productCardName: { fontSize: 13, fontWeight: '700', color: COLORS.ink },
  productCardUnit: { fontSize: 11, color: COLORS.muted, marginTop: 2 },
  productCardRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginTop: SPACING.sm },
  productCardPrice: { fontSize: 15, fontWeight: '800', color: COLORS.ink, fontVariant: ['tabular-nums'] },
  stepper: { flexDirection: 'row', alignItems: 'center', borderWidth: 1, borderColor: COLORS.line, borderRadius: RADII.md, backgroundColor: COLORS.surface, overflow: 'hidden' },
  stepBtn: { minWidth: TOUCH_TARGET.minSize, minHeight: TOUCH_TARGET.minSize, alignItems: 'center', justifyContent: 'center' },
  stepBtnText: { fontSize: 18, fontWeight: '700', color: COLORS.inkSoft },
  stepValue: { minWidth: 32, textAlign: 'center', fontWeight: '700', fontVariant: ['tabular-nums'] },
  btnPrimary: { minHeight: 46, borderRadius: RADII.md, backgroundColor: COLORS.brand, alignItems: 'center', justifyContent: 'center', paddingHorizontal: SPACING.base },
  btnPrimaryText: { color: COLORS.surface, fontWeight: '700', fontSize: 15 },
  btnSecondary: { minHeight: 46, borderRadius: RADII.md, borderWidth: 1, borderColor: COLORS.line, backgroundColor: COLORS.surface, alignItems: 'center', justifyContent: 'center', paddingHorizontal: SPACING.base },
  btnSecondaryText: { color: COLORS.inkSoft, fontWeight: '700', fontSize: 15 },
  fieldLabel: { fontSize: 13, fontWeight: '600', color: COLORS.inkSoft, marginBottom: SPACING.xs },
  fieldHint: { fontSize: 11, color: COLORS.muted, marginTop: SPACING.xs },
  input: { minHeight: TOUCH_TARGET.minSize, borderWidth: 1, borderColor: COLORS.line, borderRadius: RADII.md, backgroundColor: COLORS.surface, paddingHorizontal: SPACING.md, fontSize: 15, color: COLORS.ink },
  empty: { alignItems: 'center', gap: SPACING.sm, paddingVertical: 48, paddingHorizontal: SPACING.xl },
  emptyTitle: { fontSize: 17, fontWeight: '700', color: COLORS.ink, textAlign: 'center' },
});
