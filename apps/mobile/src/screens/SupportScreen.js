import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Alert, FlatList, KeyboardAvoidingView, Platform, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { useNavigation } from '@react-navigation/native';

import { api } from '../lib/api';
import { useAuth } from '../lib/auth';
import { COLORS, formatDateTime } from '../lib/format';
import { Badge, Card, EmptyState, ErrorState, Field, ListSkeleton, Muted, PrimaryButton, SecondaryButton } from '../components/ui';

const CATEGORIES = [
  ['ORDER', 'Order issue'],
  ['MISSING_ITEM', 'Missing item'],
  ['WRONG_PRODUCT', 'Wrong product'],
  ['DAMAGED_PRODUCT', 'Damaged product'],
  ['DELIVERY_DELAY', 'Delivery delay'],
  ['PAYMENT', 'Payment issue'],
  ['REFUND', 'Refund issue'],
  ['PRODUCT_QUALITY', 'Product quality'],
  ['ACCOUNT', 'Account issue'],
  ['OTHER', 'Other'],
];

export default function SupportScreen() {
  const navigation = useNavigation();
  const { isAuthed, ready } = useAuth();
  const [items, setItems] = useState(null);
  const [error, setError] = useState(null);
  const [showForm, setShowForm] = useState(false);
  const [selectedId, setSelectedId] = useState(null);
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
      const res = await api('/support/tickets', { method: 'POST', body: form });
      setShowForm(false);
      setForm({ category: 'ORDER', subject: '', description: '' });
      load();
      if (res?.ticket?.id) setSelectedId(res.ticket.id);
    } catch (e) { Alert.alert('Error', e.message); }
    finally { setBusy(false); }
  };

  if (!ready) return null;
  if (!isAuthed) {
    return <EmptyState title="Sign in to contact support" action={<PrimaryButton title="Sign in" onPress={() => navigation.getParent()?.navigate('Login')} />} />;
  }

  if (selectedId != null) {
    return <TicketChatView ticketId={selectedId} onBack={() => { setSelectedId(null); load(); }} />;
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
            <Pressable onPress={() => setShowForm(!showForm)} style={styles.addBtn}>
              <Text style={styles.addBtnText}>{showForm ? 'Cancel' : '+ New'}</Text>
            </Pressable>
          </View>
          {showForm && (
            <Card>
              <Field label="Category">
                <View style={styles.catRow}>
                  {CATEGORIES.map(([c, label]) => (
                    <Pressable key={c} onPress={() => setForm({ ...form, category: c })} style={[styles.catChip, form.category === c && styles.catChipOn]}>
                      <Text style={[styles.catChipText, form.category === c && { color: '#fff' }]}>{label}</Text>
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
          <Pressable onPress={() => setSelectedId(t.id)}>
            <Card>
              <View style={{ flexDirection: 'row', justifyContent: 'space-between', gap: 8 }}>
                <View style={{ flex: 1 }}>
                  <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}>
                    <Text style={{ fontWeight: '700', color: COLORS.ink }} numberOfLines={1}>{t.ticketNumber || `#${t.id}`}</Text>
                    {t.unreadCount > 0 && (
                      <View style={styles.unreadPill}><Text style={styles.unreadText}>{t.unreadCount} new</Text></View>
                    )}
                  </View>
                  <Text style={{ fontWeight: '600', color: COLORS.ink, marginTop: 2 }} numberOfLines={1}>{t.subject}</Text>
                  {!!t.lastMessagePreview && <Muted numberOfLines={1}>{t.lastMessagePreview}</Muted>}
                  <Muted style={{ fontSize: 11, marginTop: 4 }}>{(t.category || '').replace(/_/g, ' ')} · {formatDateTime(t.lastActivityAt || t.updatedAt || t.createdAt)}</Muted>
                </View>
                <Badge tone="neutral">{(t.status || 'OPEN').replace(/_/g, ' ')}</Badge>
              </View>
            </Card>
          </Pressable>
        );
      }}
    />
  );
}

function TicketChatView({ ticketId, onBack }) {
  const [data, setData] = useState(null);
  const [error, setError] = useState(null);
  const [text, setText] = useState('');
  const [busy, setBusy] = useState(false);
  const maxIdRef = useRef(0);

  const load = useCallback(() => {
    setError(null);
    api(`/support/tickets/${ticketId}`).then((d) => {
      setData(d);
      const msgs = d?.messages || [];
      if (msgs.length) maxIdRef.current = Math.max(maxIdRef.current, ...msgs.map((m) => m.id));
    }).catch((e) => setError(e));
  }, [ticketId]);

  useEffect(() => { load(); }, [load]);

  useEffect(() => {
    if (!data) return undefined;
    let cancelled = false;
    const poll = setInterval(async () => {
      try {
        const fresh = await api(`/support/tickets/${ticketId}/messages`, { params: { afterId: maxIdRef.current } });
        if (cancelled || !fresh?.length) return;
        fresh.forEach((m) => { maxIdRef.current = Math.max(maxIdRef.current, m.id); });
        setData((d) => {
          if (!d) return d;
          const seen = new Set((d.messages || []).map((m) => m.id));
          return { ...d, messages: [...(d.messages || []), ...fresh.filter((m) => !seen.has(m.id))] };
        });
      } catch { /* retry next tick */ }
    }, 4000);
    return () => { cancelled = true; clearInterval(poll); };
  }, [ticketId, data != null]);

  const send = async () => {
    const body = text.trim();
    if (!body) return;
    setBusy(true);
    try {
      const res = await api(`/support/tickets/${ticketId}/messages`, { method: 'POST', body: { body } });
      setText('');
      if (res?.id) maxIdRef.current = Math.max(maxIdRef.current, res.id);
      setData((d) => d && { ...d, messages: [...(d.messages || []), res] });
    } catch (e) { Alert.alert('Error', e.message); }
    finally { setBusy(false); }
  };

  const reopen = async () => {
    if (busy) return;
    setBusy(true);
    try {
      const d = await api(`/support/tickets/${ticketId}/reopen`, { method: 'POST', body: {} });
      setData(d);
    } catch (e) { Alert.alert('Error', e.message); }
    finally { setBusy(false); }
  };

  if (error) return <View style={{ padding: 14 }}><SecondaryButton title="← All tickets" onPress={onBack} /><ErrorState message={error?.message} onRetry={load} /></View>;
  if (!data) return <View style={{ padding: 14 }}><ListSkeleton height={80} /></View>;

  const t = data.ticket;
  const messages = data.messages || [];
  const closed = t.status === 'CLOSED';
  const resolved = t.status === 'RESOLVED';

  return (
    <KeyboardAvoidingView style={{ flex: 1 }} behavior={Platform.OS === 'ios' ? 'padding' : 'height'} keyboardVerticalOffset={Platform.OS === 'ios' ? 88 : 0}>
    <View style={{ flex: 1, padding: 14, gap: 10 }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' }}>
        <Pressable onPress={onBack}><Text style={{ color: COLORS.brand, fontWeight: '700' }}>← All tickets</Text></Pressable>
        <Badge tone="neutral">{(t.status || 'OPEN').replace(/_/g, ' ')}</Badge>
      </View>
      <Text style={{ fontSize: 16, fontWeight: '800', color: COLORS.ink }} numberOfLines={2}>{t.ticketNumber} — {t.subject}</Text>
      <FlatList
        data={messages}
        keyboardShouldPersistTaps="handled"
        keyExtractor={(m) => String(m.id)}
        contentContainerStyle={{ gap: 8, paddingVertical: 8 }}
        renderItem={({ item: m }) => (
          <View style={[styles.bubble, m.staff ? styles.bubbleStaff : styles.bubbleMine]}>
            <Text style={[styles.senderLabel, !m.staff && { color: 'rgba(255,255,255,0.8)' }]}>{m.staff ? 'Support Team' : 'You'}</Text>
            <Text style={{ color: m.staff ? COLORS.ink : '#fff', fontSize: 14 }}>{m.body}</Text>
            <Text style={{ fontSize: 10, marginTop: 4, color: m.staff ? COLORS.muted : 'rgba(255,255,255,0.7)' }}>{formatDateTime(m.createdAt)}</Text>
          </View>
        )}
      />
      {resolved && (
        <SecondaryButton title="Reopen ticket" onPress={reopen} loading={busy} disabled={busy} />
      )}
      {!closed && (
        <View style={{ flexDirection: 'row', gap: 8, alignItems: 'center' }}>
          <TextInput
            style={[styles.input, { flex: 1 }]}
            placeholder="Write a message…"
            value={text}
            onChangeText={setText}
          />
          <Pressable onPress={send} disabled={busy || !text.trim()} style={[styles.addBtn, (busy || !text.trim()) && { opacity: 0.5 }]}>
            <Text style={styles.addBtnText}>{busy ? '…' : 'Send'}</Text>
          </Pressable>
        </View>
      )}
    </View>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  addBtn: { backgroundColor: COLORS.brand, borderRadius: 8, paddingHorizontal: 14, paddingVertical: 10 },
  addBtnText: { color: '#fff', fontWeight: '700', fontSize: 13 },
  catRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 6 },
  catChip: { borderWidth: 1, borderColor: COLORS.line, borderRadius: 999, paddingHorizontal: 10, paddingVertical: 5, backgroundColor: '#fff' },
  catChipOn: { backgroundColor: COLORS.brand, borderColor: COLORS.brand },
  catChipText: { fontSize: 11, fontWeight: '700', color: COLORS.inkSoft },
  input: { height: 44, borderWidth: 1, borderColor: COLORS.line, borderRadius: 8, backgroundColor: '#fff', paddingHorizontal: 12, fontSize: 14, color: COLORS.ink },
  unreadPill: { backgroundColor: '#dc2626', borderRadius: 999, paddingHorizontal: 6, paddingVertical: 2 },
  unreadText: { color: '#fff', fontSize: 10, fontWeight: '700' },
  bubble: { maxWidth: '82%', borderRadius: 14, padding: 10 },
  bubbleStaff: { alignSelf: 'flex-start', backgroundColor: '#fff', borderWidth: 1, borderColor: COLORS.line },
  bubbleMine: { alignSelf: 'flex-end', backgroundColor: COLORS.brand },
  senderLabel: { fontSize: 10, fontWeight: '700', color: COLORS.brand, marginBottom: 2 },
});
