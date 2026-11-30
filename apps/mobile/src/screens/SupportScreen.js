import React, { useCallback, useEffect, useState } from 'react';
import { Alert, FlatList, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { useNavigation } from '@react-navigation/native';

import { api } from '../lib/api';
import { useAuth } from '../lib/auth';
import { COLORS, formatDateTime } from '../lib/format';
import { Badge, Card, EmptyState, ErrorState, Field, ListSkeleton, Muted, PrimaryButton } from '../components/ui';

const CATEGORIES = ['ORDER', 'PAYMENT', 'DELIVERY', 'PRODUCT', 'OTHER'];

export default function SupportScreen() {
  const navigation = useNavigation();
  const { isAuthed, ready } = useAuth();
  const [items, setItems] = useState(null);
  const [error, setError] = useState(null);
  const [showForm, setShowForm] = useState(false);
  const [form, setForm] = useState({ category: 'ORDER', subject: '', description: '' });
  const [busy, setBusy] = useState(false);

  const load = useCallback(() => {
    setError(null);
    api('/support/tickets', { params: { size: 30 } })
      .then((r) => setItems(r.content || r || []))
      .catch((e) => setError(e));
  }, []);
  useEffect(() => { if (ready && isAuthed) load(); }, [ready, isAuthed, load]);

  const submit = async () => {
    setBusy(true);
    try {
      await api('/support/tickets', { method: 'POST', body: form });
      setShowForm(false); setForm({ category: 'ORDER', subject: '', description: '' }); load();
    } catch (e) { Alert.alert('Error', e.message); }
    finally { setBusy(false); }
  };

  if (!ready) return null;
  if (!isAuthed) {
    return <EmptyState title="Sign in to contact support" action={<PrimaryButton title="Sign in" onPress={() => navigation.getParent()?.navigate('Login')} />} />;
  }

  return (
    <FlatList
      data={items || []}
      keyExtractor={(t) => String(t.id ?? t.ticket?.id)}
      contentContainerStyle={{ padding: 14, paddingBottom: 40, gap: 10 }}
      ListHeaderComponent={
        <View style={{ gap: 10, marginBottom: 4 }}>
          <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' }}>
            <Text style={{ fontSize: 22, fontWeight: '800', color: COLORS.ink }}>Help & support</Text>
            <Pressable onPress={() => setShowForm(!showForm)} style={styles.addBtn}><Text style={styles.addBtnText}>+ New</Text></Pressable>
          </View>
          {showForm && (
            <Card>
              <Field label="Category">
                <View style={styles.catRow}>
                  {CATEGORIES.map((c) => (
                    <Pressable key={c} onPress={() => setForm({ ...form, category: c })} style={[styles.catChip, form.category === c && styles.catChipOn]}>
                      <Text style={[styles.catChipText, form.category === c && { color: '#fff' }]}>{c}</Text>
                    </Pressable>
                  ))}
                </View>
              </Field>
              <Field label="Subject"><TextInput style={styles.input} value={form.subject} onChangeText={(v) => setForm({ ...form, subject: v })} /></Field>
              <Field label="Describe the issue"><TextInput style={[styles.input, { height: 90, textAlignVertical: 'top' }]} multiline value={form.description} onChangeText={(v) => setForm({ ...form, description: v })} /></Field>
              <PrimaryButton title={busy ? 'Submitting…' : 'Submit ticket'} onPress={submit} loading={busy} disabled={!form.subject.trim() || !form.description.trim()} />
            </Card>
          )}
        </View>
      }
      ListEmptyComponent={
        error ? <ErrorState message={error?.message} onRetry={load} />
          : items == null ? <ListSkeleton height={64} />
          : <EmptyState title="No support tickets" body="Questions about an order? Create a ticket and we'll help." />
      }
      renderItem={({ item }) => {
        const t = item.ticket || item;
        return (
          <Card>
            <View style={{ flexDirection: 'row', justifyContent: 'space-between', gap: 8 }}>
              <View style={{ flex: 1 }}>
                <Text style={{ fontWeight: '700', color: COLORS.ink }} numberOfLines={1}>{t.ticketNumber || `#${t.id}`}</Text>
                <Muted numberOfLines={2}>{t.subject}</Muted>
                <Muted style={{ fontSize: 11, marginTop: 4 }}>{t.category || ''} · {formatDateTime(t.updatedAt || t.createdAt)}</Muted>
              </View>
              <Badge tone="neutral">{(t.status || 'OPEN').replace(/_/g, ' ')}</Badge>
            </View>
          </Card>
        );
      }}
    />
  );
}

const styles = StyleSheet.create({
  addBtn: { backgroundColor: COLORS.brand, borderRadius: 8, paddingHorizontal: 12, paddingVertical: 8 },
  addBtnText: { color: '#fff', fontWeight: '700', fontSize: 13 },
  catRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 6 },
  catChip: { borderWidth: 1, borderColor: COLORS.line, borderRadius: 999, paddingHorizontal: 10, paddingVertical: 5, backgroundColor: '#fff' },
  catChipOn: { backgroundColor: COLORS.brand, borderColor: COLORS.brand },
  catChipText: { fontSize: 11, fontWeight: '700', color: COLORS.inkSoft },
  input: { height: 44, borderWidth: 1, borderColor: COLORS.line, borderRadius: 8, backgroundColor: '#fff', paddingHorizontal: 12, fontSize: 14, color: COLORS.ink },
});
