import React, { useCallback, useEffect, useState } from 'react';
import { Alert, FlatList, Pressable, RefreshControl, StyleSheet, Text, View } from 'react-native';
import { useNavigation } from '@react-navigation/native';

import { api } from '../lib/api';
import { useAuth } from '../lib/auth';
import { COLORS } from '../lib/format';
import { Badge, Card, EmptyState, ErrorState, Field, H1, Input, ListSkeleton, Muted, PrimaryButton } from '../components/ui';

const EMPTY = { label: 'Home', contactName: '', contactPhone: '', line1: '', line2: '', landmark: '', area: '', city: 'Bengaluru', state: 'Karnataka', pincode: '' };

export default function AddressesScreen() {
  const navigation = useNavigation();
  const { isAuthed, ready, user, setAddressId } = useAuth();
  const [list, setList] = useState(null);
  const [error, setError] = useState(null);
  const [showForm, setShowForm] = useState(false);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState(EMPTY);
  const [busy, setBusy] = useState(false);
  const [refreshing, setRefreshing] = useState(false);

  const load = useCallback(() => {
    setError(null);
    api('/addresses').then((r) => setList(r?.content || r || [])).catch((e) => setError(e));
  }, []);
  useEffect(() => { if (ready && isAuthed) load(); }, [ready, isAuthed, load]);
  const onRefresh = async () => { setRefreshing(true); load(); setRefreshing(false); };

  if (!isAuthed) {
    return <EmptyState title="Sign in to manage addresses" action={<PrimaryButton title="Sign in" onPress={() => navigation.getParent()?.navigate('Login')} />} />;
  }

  const openNew = () => { setForm({ ...EMPTY, contactName: user?.fullName || '', contactPhone: user?.phone || '' }); setEditing('new'); setShowForm(true); };
  const openEdit = (a) => { setEditing(a); setForm({ label: a.label || 'Home', contactName: a.contactName || '', contactPhone: a.contactPhone || '', line1: a.line1 || '', line2: a.line2 || '', landmark: a.landmark || '', area: a.area || '', city: a.city || '', state: a.state || '', pincode: a.pincode || '' }); setShowForm(true); };

  const save = async () => {
    setBusy(true);
    try {
      const body = { ...form, contactPhone: String(form.contactPhone).replace(/\D/g, ''), pincode: String(form.pincode).replace(/\D/g, '') };
      if (editing === 'new') {
        const a = await api('/addresses', { method: 'POST', body });
        Alert.alert('Saved', a.matchedExisting ? 'This address is already saved' : 'Address saved');
      } else {
        await api(`/addresses/${editing.id}`, { method: 'PUT', body });
      }
      setShowForm(false); setEditing(null); load();
    } catch (e) { Alert.alert('Error', e.message); }
    finally { setBusy(false); }
  };

  const makeDefault = async (a) => {
    try { await api(`/addresses/${a.id}/default`, { method: 'POST', body: {} }); setAddressId(a.id); load(); }
    catch (e) { Alert.alert('Error', e.message); }
  };

  const remove = (a) => Alert.alert('Delete address', 'Remove this address?', [
    { text: 'Cancel', style: 'cancel' },
    { text: 'Delete', style: 'destructive', onPress: async () => { try { await api(`/addresses/${a.id}`, { method: 'DELETE' }); load(); } catch (e) { Alert.alert('Error', e.message); } } },
  ]);

  return (
    <FlatList
      data={list || []}
      keyExtractor={(a) => String(a.id)}
      contentContainerStyle={{ padding: 14, paddingBottom: 40, gap: 10 }}
      refreshControl={<RefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
      ListHeaderComponent={
        <View style={{ gap: 10, marginBottom: 4 }}>
          <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' }}>
            <H1>Addresses</H1>
            <Pressable onPress={openNew} style={styles.addBtn}><Text style={styles.addBtnText}>+ Add</Text></Pressable>
          </View>
          {showForm && (
            <Card>
              <Field label="Label"><Input value={form.label} onChangeText={(v) => setForm({ ...form, label: v })} /></Field>
              <Field label="Contact name"><Input value={form.contactName} onChangeText={(v) => setForm({ ...form, contactName: v })} /></Field>
              <Field label="Contact phone"><Input keyboardType="phone-pad" maxLength={10} value={String(form.contactPhone)} onChangeText={(v) => setForm({ ...form, contactPhone: v.replace(/\D/g, '').slice(0, 10) })} /></Field>
              <Field label="Address line"><Input value={form.line1} onChangeText={(v) => setForm({ ...form, line1: v })} placeholder="House no, street" /></Field>
              <Field label="Address line 2 (optional)"><Input value={form.line2} onChangeText={(v) => setForm({ ...form, line2: v })} placeholder="Apartment, block" /></Field>
              <Field label="Area / locality"><Input value={form.area} onChangeText={(v) => setForm({ ...form, area: v })} /></Field>
              <Field label="Landmark (optional)"><Input value={form.landmark} onChangeText={(v) => setForm({ ...form, landmark: v })} /></Field>
              <Field label="Pincode"><Input keyboardType="number-pad" maxLength={6} value={String(form.pincode)} onChangeText={(v) => setForm({ ...form, pincode: v.replace(/\D/g, '') })} /></Field>
              <View style={{ flexDirection: 'row', gap: 10, marginTop: 4 }}>
                <View style={{ flex: 1 }}><PrimaryButton title={busy ? 'Saving…' : 'Save'} onPress={save} loading={busy} disabled={!form.line1 || !form.pincode} /></View>
                <View style={{ flex: 1 }}><PrimaryButton title="Cancel" onPress={() => setShowForm(false)} /></View>
              </View>
            </Card>
          )}
        </View>
      }
      ListEmptyComponent={
        error ? <ErrorState message={error?.message} onRetry={load} />
          : list == null ? <ListSkeleton />
          : <EmptyState title="No saved addresses" body="Add a delivery address to check out faster." action={<PrimaryButton title="Add address" onPress={openNew} />} />
      }
      renderItem={({ item }) => (
        <Card>
          <View style={{ flexDirection: 'row', alignItems: 'flex-start', justifyContent: 'space-between', gap: 8 }}>
            <View style={{ flex: 1 }}>
              <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
                <Text style={{ fontWeight: '700', color: COLORS.ink }}>{item.label || 'Address'}</Text>
                {item.isDefault ? <Badge tone="brand">Default</Badge> : null}
              </View>
              <Muted>{item.contactName} · {item.contactPhone}</Muted>
              <Muted style={{ marginTop: 2 }}>{[item.line1, item.area, item.city, item.pincode].filter(Boolean).join(', ')}</Muted>
            </View>
            <View style={{ gap: 6, alignItems: 'flex-end' }}>
              {!item.isDefault ? <Pressable onPress={() => makeDefault(item)}><Text style={styles.link}>Set default</Text></Pressable> : null}
              <Pressable onPress={() => openEdit(item)}><Text style={styles.link}>Edit</Text></Pressable>
              <Pressable onPress={() => remove(item)}><Text style={[styles.link, { color: COLORS.danger }]}>Delete</Text></Pressable>
            </View>
          </View>
        </Card>
      )}
    />
  );
}

const styles = StyleSheet.create({
  addBtn: { backgroundColor: COLORS.brand, borderRadius: 8, paddingHorizontal: 12, paddingVertical: 8 },
  addBtnText: { color: '#fff', fontWeight: '700', fontSize: 13 },
  link: { fontSize: 12, fontWeight: '700', color: COLORS.brand },
});
