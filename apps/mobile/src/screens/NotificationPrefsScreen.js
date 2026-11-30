import React, { useCallback, useState } from 'react';
import { Alert, ScrollView, StyleSheet, Switch, Text, View } from 'react-native';
import { useFocusEffect } from '@react-navigation/native';

import { api } from '../lib/api';
import { COLORS } from '../lib/format';
import { Muted, PrimaryButton } from '../components/ui';

const GROUPS = [
  { title: 'Order & delivery', note: 'Essential service messages', keys: [
    ['orderUpdates', 'Order updates'], ['deliveryUpdates', 'Delivery updates'],
  ]},
  { title: 'Payments & refunds', keys: [
    ['paymentUpdates', 'Payment updates'], ['refundUpdates', 'Refund updates'],
  ]},
  { title: 'Offers & news', note: 'Optional marketing messages', keys: [
    ['promotions', 'Promotions & offers'], ['newProducts', 'New products'],
    ['announcements', 'General announcements'],
  ]},
];
const FIELDS = GROUPS.flatMap((g) => g.keys.map(([k]) => k));

export default function NotificationPrefsScreen() {
  const [prefs, setPrefs] = useState(null);
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState(null);

  const load = useCallback(() => {
    setErr(null);
    api('/users/me/notification-preferences')
      .then(setPrefs)
      .catch((e) => setErr(e.message));
  }, []);
  useFocusEffect(useCallback(() => { load(); }, [load]));

  const save = async () => {
    setBusy(true); setErr(null);
    try {
      const body = {};
      FIELDS.forEach((k) => { body[k] = !!prefs[k]; });
      const res = await api('/users/me/notification-preferences', { method: 'PATCH', body });
      setPrefs(res);
      Alert.alert('Saved', 'Notification preferences updated.');
    } catch (e) { setErr(e.message); }
    finally { setBusy(false); }
  };

  if (!prefs) {
    return <View style={styles.wrap}><Muted>{err || 'Loading…'}</Muted></View>;
  }

  return (
    <ScrollView style={styles.wrap} contentContainerStyle={styles.inner}>
      <Text style={styles.h1}>Notification preferences</Text>
      <Muted>Essential order and security messages can&apos;t be switched off.</Muted>
      {GROUPS.map((g) => (
        <View key={g.title} style={styles.card}>
          <Text style={styles.cardTitle}>{g.title}</Text>
          {!!g.note && <Text style={styles.cardNote}>{g.note}</Text>}
          {g.keys.map(([k, label]) => (
            <View key={k} style={styles.row}>
              <Text style={styles.rowLabel}>{label}</Text>
              <Switch value={!!prefs[k]} onValueChange={(v) => setPrefs({ ...prefs, [k]: v })}
                trackColor={{ true: COLORS.brand }} />
            </View>
          ))}
        </View>
      ))}
      {!!err && <Text style={styles.err}>{err}</Text>}
      <PrimaryButton title={busy ? 'Saving…' : 'Save preferences'} onPress={save} disabled={busy} />
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  wrap: { flex: 1, backgroundColor: COLORS.canvas },
  inner: { padding: 16, paddingBottom: 40 },
  h1: { fontSize: 20, fontWeight: '700', color: COLORS.ink, marginBottom: 4 },
  card: { backgroundColor: '#fff', borderRadius: 12, borderWidth: 1, borderColor: COLORS.line, padding: 14, marginTop: 14 },
  cardTitle: { fontSize: 14, fontWeight: '700', color: COLORS.ink },
  cardNote: { fontSize: 12, color: COLORS.muted, marginTop: 2, marginBottom: 6 },
  row: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', paddingVertical: 8 },
  rowLabel: { fontSize: 14, color: COLORS.ink },
  err: { color: '#c0392b', fontSize: 13, marginTop: 12 },
});
