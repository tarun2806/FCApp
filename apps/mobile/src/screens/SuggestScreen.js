import React, { useCallback, useState } from 'react';
import { Alert, KeyboardAvoidingView, Platform, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { useFocusEffect } from '@react-navigation/native';

import { api } from '../lib/api';
import { COLORS } from '../lib/format';
import { Muted, PrimaryButton } from '../components/ui';

const CATEGORIES = [
  ['VEGETABLES', 'Vegetables'], ['FRUITS', 'Fruits'], ['FLOWERS', 'Flowers'],
  ['SPROUTS', 'Sprouts'], ['MASALA_ITEMS', 'Masala Items'], ['OTHER', 'Other'],
];
const CAT_LABEL = Object.fromEntries(CATEGORIES);
const STATUS_COLOR = { PENDING: '#c77d0a', IN_REVIEW: '#2563a8', ACCEPTED: '#1e8e4e', REJECTED: '#c0392b' };

export default function SuggestScreen() {
  const [form, setForm] = useState({ productName: '', category: 'VEGETABLES', brand: '', description: '' });
  const [items, setItems] = useState([]);
  const [busy, setBusy] = useState(false);

  const load = useCallback(() => {
    api('/product-suggestions', { params: { size: 20 } })
      .then((p) => setItems(p.content || [])).catch(() => {});
  }, []);
  useFocusEffect(useCallback(() => { load(); }, [load]));

  const submit = async () => {
    if (!form.productName.trim() || busy) return;
    setBusy(true);
    try {
      await api('/product-suggestions', { method: 'POST', body: form });
      Alert.alert('Submitted', 'Thanks! Our team will review your suggestion.');
      setForm({ productName: '', category: 'VEGETABLES', brand: '', description: '' });
      load();
    } catch (e) {
      Alert.alert('Could not submit', e.message || 'Please try again.');
    } finally { setBusy(false); }
  };

  return (
    <KeyboardAvoidingView style={styles.wrap} behavior={Platform.OS === 'ios' ? 'padding' : undefined}>
    <ScrollView style={styles.wrap} contentContainerStyle={styles.inner} keyboardShouldPersistTaps="handled">
      <Text style={styles.h1}>Suggest a product</Text>
      <Muted>Tell us what you'd like us to stock. Our team reviews every suggestion.</Muted>

      <Text style={styles.label}>Product name *</Text>
      <TextInput style={styles.input} value={form.productName} maxLength={200}
        onChangeText={(v) => setForm({ ...form, productName: v })} placeholder="e.g. Kiwi fruit" />

      <Text style={styles.label}>Category</Text>
      <View style={styles.chips}>
        {CATEGORIES.map(([v, l]) => (
          <Pressable key={v} onPress={() => setForm({ ...form, category: v })}
            style={[styles.chip, form.category === v && styles.chipOn]}>
            <Text style={[styles.chipTxt, form.category === v && styles.chipTxtOn]}>{l}</Text>
          </Pressable>
        ))}
      </View>

      <Text style={styles.label}>Brand (optional)</Text>
      <TextInput style={styles.input} value={form.brand} maxLength={100}
        onChangeText={(v) => setForm({ ...form, brand: v })} />

      <Text style={styles.label}>Comments (optional)</Text>
      <TextInput style={[styles.input, { height: 80 }]} value={form.description} maxLength={1000}
        onChangeText={(v) => setForm({ ...form, description: v })} multiline />

      <PrimaryButton title={busy ? 'Submitting…' : 'Submit suggestion'} onPress={submit}
        disabled={busy || !form.productName.trim()} />

      {items.length > 0 && (
        <>
          <Text style={[styles.h1, { marginTop: 24 }]}>Your suggestions</Text>
          {items.map((s) => (
            <View key={s.id} style={styles.row}>
              <View style={{ flex: 1 }}>
                <Text style={styles.rowTitle}>{s.productName}</Text>
                <Text style={styles.rowSub}>{CAT_LABEL[s.category] || s.category}{s.brand ? ` · ${s.brand}` : ''}</Text>
                {!!s.adminNote && <Text style={styles.rowNote}>Note: {s.adminNote}</Text>}
              </View>
              <Text style={[styles.badge, { color: STATUS_COLOR[s.status] || '#6b7280' }]}>
                {s.status.replace(/_/g, ' ')}
              </Text>
            </View>
          ))}
        </>
      )}
    </ScrollView>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  wrap: { flex: 1, backgroundColor: COLORS.canvas },
  inner: { padding: 16, paddingBottom: 40 },
  h1: { fontSize: 20, fontWeight: '700', color: COLORS.ink, marginBottom: 4 },
  label: { fontSize: 13, fontWeight: '600', color: COLORS.ink, marginTop: 14, marginBottom: 6 },
  input: { borderWidth: 1, borderColor: COLORS.line, borderRadius: 8, padding: 10, fontSize: 15, backgroundColor: '#fff' },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  chip: { borderWidth: 1, borderColor: COLORS.line, borderRadius: 999, paddingHorizontal: 12, paddingVertical: 6, backgroundColor: '#fff' },
  chipOn: { backgroundColor: COLORS.brand, borderColor: COLORS.brand },
  chipTxt: { fontSize: 13, color: COLORS.ink },
  chipTxtOn: { color: '#fff', fontWeight: '600' },
  row: { flexDirection: 'row', alignItems: 'center', backgroundColor: '#fff', borderRadius: 10, borderWidth: 1, borderColor: COLORS.line, padding: 12, marginTop: 8 },
  rowTitle: { fontSize: 14, fontWeight: '600', color: COLORS.ink },
  rowSub: { fontSize: 12, color: COLORS.muted, marginTop: 2 },
  rowNote: { fontSize: 12, color: COLORS.muted, marginTop: 4, fontStyle: 'italic' },
  badge: { fontSize: 11, fontWeight: '700', marginLeft: 8 },
});
