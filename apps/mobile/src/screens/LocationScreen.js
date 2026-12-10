import React, { useState } from 'react';
import { Alert, Linking, Pressable, StyleSheet, Text, View } from 'react-native';
import * as Location from 'expo-location';

import { api } from '../lib/api';
import { useAuth } from '../lib/auth';
import { useCart } from '../lib/cart';
import { COLORS, etaLabel, money } from '../lib/format';
import { Badge, Card, Field, H1, Input, Muted, PrimaryButton } from '../components/ui';
import MapPicker from '../components/MapPicker';

export default function LocationScreen({ navigation }) {
  const { location, setLocation, isAuthed, user, setAddressId, onboarded, completeOnboarding } = useAuth();
  const { cart, refreshContext } = useCart();
  const [tab, setTab] = useState('map');
  const [locating, setLocating] = useState(false);
  const [discovering, setDiscovering] = useState(false);
  const [result, setResult] = useState(null);
  const [geoError, setGeoError] = useState('');
  const [error, setError] = useState('');
  const [form, setForm] = useState({ line1: '', line2: '', area: '', landmark: '', city: 'Bengaluru', state: 'Karnataka', pincode: '', contactName: user?.fullName || '', contactPhone: user?.phone || '' });
  const [manualAddressId, setManualAddressId] = useState(null);
  const [notifyPhone, setNotifyPhone] = useState('');
  const [notifyDone, setNotifyDone] = useState(false);

  const runDiscovery = async (payload) => {
    setDiscovering(true); setError('');
    try {
      const res = await api('/store-discovery', { method: 'POST', body: payload, auth: isAuthed });
      setResult(res);
      if (res.serviceable && res.recommendedStoreId) {
        const outlet = res.outlets.find((o) => o.storeId === res.recommendedStoreId) || res.outlets[0];
        const aid = payload.addressId || manualAddressId || location?.addressId || null;
        setLocation({ storeId: outlet.storeId, outletName: outlet.name, label: outlet.area || outlet.name, addressId: aid, latitude: res.location?.latitude, longitude: res.location?.longitude });
        if (aid) setAddressId(aid);
        await refreshContext();
        finish();
      }
    } catch (e) { setError(e.message || 'Discovery failed'); }
    finally { setDiscovering(false); }
  };

  const finish = () => {
    completeOnboarding();
    if (navigation.canGoBack()) navigation.goBack();
  };

  const useGps = async () => {
    setGeoError(''); setLocating(true);
    try {
      const { status } = await Location.requestForegroundPermissionsAsync();
      if (status !== 'granted') {
        setGeoError('Location permission denied — enter your address instead.');
        setLocating(false); return;
      }
      const pos = await Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.Balanced });
      setLocating(false);
      await runDiscovery({ latitude: pos.coords.latitude, longitude: pos.coords.longitude });
    } catch {
      setLocating(false);
      setGeoError('Could not get your location — enter your address instead.');
    }
  };

  const composeQuery = () =>
    [form.line1, form.line2, form.landmark, form.area, form.city, form.state, form.pincode]
      .map((s) => (s || '').trim()).filter(Boolean).join(', ');

  const geocodeForm = async () => {
    const q = composeQuery();
    if (!q) return null;
    try {
      const res = await api('/geo/search', { params: { q, limit: 1 }, auth: false, noCache: true });
      const r = res?.results?.[0];
      const lat = Number(r?.latitude);
      const lng = Number(r?.longitude);
      if (!Number.isFinite(lat) || !Number.isFinite(lng)) return null;
      return { latitude: lat, longitude: lng };
    } catch {
      return null;
    }
  };

  const submitManual = async () => {
    if (isAuthed) {
      try {
        const addr = await api('/addresses', { method: 'POST', body: { ...form, label: 'Home' } });
        setManualAddressId(addr.id);
        setAddressId(addr.id);
        const geo = await geocodeForm();
        await runDiscovery(geo ? { ...geo, addressId: addr.id } : { addressId: addr.id });
        return;
      } catch (e) { setError(e.message || 'Could not save address'); return; }
    }
    const geo = await geocodeForm();
    await runDiscovery(geo || { pincode: form.pincode });
  };

  const pickOutlet = async (outlet) => {
    const aid = location?.addressId ?? manualAddressId;
    if (aid) setAddressId(aid);
    setLocation({ storeId: outlet.storeId, outletName: outlet.name, label: outlet.area || outlet.name, addressId: aid ?? null });
    await refreshContext();
    finish();
  };

  return (
    <View style={styles.screen}>
      <View style={styles.pad}>
        <H1>Delivery location</H1>
        <Muted>We use this to show the right outlet, prices and delivery fee.</Muted>

        <View style={styles.tabs}>
          {[['map', 'Pick on map'], ['gps', 'Current location'], ['manual', 'Enter address']].map(([k, label]) => (
            <Pressable key={k} onPress={() => setTab(k)} style={[styles.tab, tab === k && styles.tabActive]}>
              <Text style={[styles.tabText, tab === k && { color: '#fff' }]}>{label}</Text>
            </Pressable>
          ))}
        </View>

        <Card style={{ marginTop: 12 }}>
          {tab === 'map' ? (
            <MapPicker busy={discovering}
              onConfirm={({ latitude, longitude }) => runDiscovery({ latitude, longitude })} />
          ) : tab === 'gps' ? (
            <View style={{ gap: 10 }}>
              <Muted>We'll ask for location permission to find the nearest outlet. You can always enter your address instead.</Muted>
              <PrimaryButton title={locating || discovering ? 'Locating…' : 'Detect my location'} onPress={useGps} loading={locating || discovering} />
              {!!geoError && <Text style={styles.warn}>{geoError}</Text>}
            </View>
          ) : (
            <View style={{ gap: 10 }}>
              {!isAuthed && <Muted>Sign in to save this address for faster checkout.</Muted>}
              {isAuthed && <>
                <Field label="Contact name"><Input value={form.contactName} onChangeText={(v) => setForm({ ...form, contactName: v })} /></Field>
                <Field label="Contact phone"><Input keyboardType="phone-pad" maxLength={10} value={form.contactPhone.replace(/\D/g, '').slice(-10)} onChangeText={(v) => setForm({ ...form, contactPhone: v.replace(/\D/g, '').slice(0, 10) })} /></Field>
              </>}
              <Field label="Address line"><Input placeholder="House no, street" value={form.line1} onChangeText={(v) => setForm({ ...form, line1: v })} /></Field>
              <Field label="Address line 2 (optional)"><Input placeholder="Apartment, block" value={form.line2} onChangeText={(v) => setForm({ ...form, line2: v })} /></Field>
              <View style={{ flexDirection: 'row', gap: 10 }}>
                <View style={{ flex: 1 }}><Field label="Area / locality"><Input value={form.area} onChangeText={(v) => setForm({ ...form, area: v })} /></Field></View>
                <View style={{ flex: 1 }}><Field label="Landmark (optional)"><Input value={form.landmark} onChangeText={(v) => setForm({ ...form, landmark: v })} /></Field></View>
              </View>
              <View style={{ flexDirection: 'row', gap: 10 }}>
                <View style={{ flex: 1 }}><Field label="City"><Input value={form.city} onChangeText={(v) => setForm({ ...form, city: v })} /></Field></View>
                <View style={{ flex: 1 }}><Field label="State"><Input value={form.state} onChangeText={(v) => setForm({ ...form, state: v })} /></Field></View>
              </View>
              <Field label="Pincode"><Input keyboardType="number-pad" maxLength={6} value={form.pincode} onChangeText={(v) => setForm({ ...form, pincode: v.replace(/\D/g, '').slice(0, 6) })} /></Field>
              <PrimaryButton title={discovering ? 'Checking outlets…' : 'Check delivery availability'} onPress={submitManual} loading={discovering} disabled={!form.line1 || !form.pincode} />
            </View>
          )}
          {discovering && <Muted style={{ marginTop: 10 }}>Checking which outlets serve you…</Muted>}
          {!!error && <Text style={styles.error}>{error}</Text>}
        </Card>

        {result && (
          <Card style={{ marginTop: 12 }}>
            {result.serviceable ? (
              <>
                <Text style={styles.ok}>✓ We deliver to you</Text>
                <View style={{ gap: 8, marginTop: 10 }}>
                  {result.outlets.map((o) => (
                    <Pressable key={o.storeId} onPress={() => pickOutlet(o)} style={[styles.outlet, o.recommended && { borderColor: COLORS.brand, backgroundColor: COLORS.brandSoft }]}>
                      <View style={{ flex: 1 }}>
                        <Text style={{ fontWeight: '700', color: COLORS.ink }}>{o.name}</Text>
                        <Muted>{[o.area, o.distanceKm != null ? `${Number(o.distanceKm).toFixed(1)} km` : null, etaLabel(o.etaMinutes), o.openNow === false ? 'Closed now' : null].filter(Boolean).join(' · ')}</Muted>
                      </View>
                      <View style={{ alignItems: 'flex-end' }}>
                        <Text style={{ fontWeight: '700', color: COLORS.ink }}>{money(o.deliveryFee)}</Text>
                        <Muted>{o.recommended ? 'recommended' : 'delivery fee'}</Muted>
                      </View>
                    </Pressable>
                  ))}
                </View>
                {result.unavailableOutlets?.length > 0 && (
                  <View style={{ marginTop: 12 }}>
                    <Text style={styles.sectionLabel}>NEARBY OUTLETS NOT TAKING ORDERS</Text>
                    {result.unavailableOutlets.map((o) => (
                      <Text key={o.storeId} style={styles.unavailableText}>
                        {o.name}{o.area ? ` · ${o.area}` : ''} — {o.reason}
                      </Text>
                    ))}
                  </View>
                )}
              </>
            ) : (
              <View style={{ alignItems: 'center', paddingVertical: 12 }}>
                <Text style={{ fontSize: 32 }}>📍</Text>
                <Text style={{ fontWeight: '700', color: COLORS.ink, marginTop: 6 }}>We don't deliver to this address yet</Text>
                <Muted style={{ textAlign: 'center' }}>We're expanding soon. Leave your number and we'll let you know.</Muted>
                {notifyDone ? (
                  <Text style={{ color: COLORS.success, fontWeight: '600', marginTop: 12 }}>Thanks! We'll notify you.</Text>
                ) : (
                  <View style={{ flexDirection: 'row', gap: 8, marginTop: 12, width: '100%' }}>
                    <Input style={{ flex: 1 }} keyboardType="phone-pad" placeholder="Mobile number" value={notifyPhone} onChangeText={setNotifyPhone} />
                    <Pressable style={styles.notifyBtn} onPress={async () => {
                      try {
                        await api('/support/tickets', { method: 'POST', body: { category: 'OTHER', subject: 'Notify me for new outlet', description: `Please notify ${notifyPhone} when delivery expands to my area.` } });
                        setNotifyDone(true);
                      } catch { Alert.alert('Error', 'Could not submit. Try again.'); }
                    }}><Text style={{ color: '#fff', fontWeight: '700' }}>Notify me</Text></Pressable>
                  </View>
                )}
              </View>
            )}
          </Card>
        )}

        {cart?.storeName && <Muted style={{ marginTop: 12 }}>Current cart outlet: {cart.storeName} — changing location may require cart review.</Muted>}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: COLORS.canvas },
  pad: { padding: 16, paddingBottom: 40 },
  tabs: { flexDirection: 'row', gap: 8, marginTop: 12 },
  tab: { flex: 1, paddingVertical: 10, borderRadius: 999, borderWidth: 1, borderColor: COLORS.line, backgroundColor: '#fff', alignItems: 'center' },
  tabActive: { backgroundColor: COLORS.brand, borderColor: COLORS.brand },
  tabText: { fontSize: 13, fontWeight: '600', color: COLORS.inkSoft },
  warn: { color: COLORS.warning, fontSize: 13 },
  error: { color: COLORS.danger, fontSize: 13, marginTop: 8 },
  ok: { color: COLORS.success, fontWeight: '700' },
  outlet: { flexDirection: 'row', alignItems: 'center', borderWidth: 1, borderColor: COLORS.line, borderRadius: 10, padding: 12, gap: 10 },
  notifyBtn: { backgroundColor: COLORS.brand, borderRadius: 10, paddingHorizontal: 14, justifyContent: 'center' },
  sectionLabel: { fontSize: 11, fontWeight: '700', color: COLORS.muted, letterSpacing: 0.5, marginBottom: 4 },
  unavailableText: { fontSize: 13, color: COLORS.inkSoft, marginTop: 2 },
});
