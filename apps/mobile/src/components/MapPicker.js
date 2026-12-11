import React, { useEffect, useRef, useState } from 'react';
import { ActivityIndicator, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import MapView, { Marker } from 'react-native-maps';
import * as Location from 'expo-location';

import { api } from '../lib/api';
import { COLORS } from '../lib/format';

/**
 * Interactive delivery-location picker.
 *
 * All geocoding routes through the backend proxy (`GET /geo/search`,
 * `GET /geo/reverse`) so the provider key, quota and rate limits stay
 * server-side and the vendor stays swappable (f2c.geo.provider). Public
 * Nominatim is deliberately NOT used — its policy forbids autocomplete-style
 * traffic. On provider outage the search shows a distinct "unavailable" state
 * and the customer can still confirm a manually placed pin.
 */

function resultLabel(r) {
  if (r.label) return r.label;
  return [r.locality, r.city, r.state, r.pincode].filter(Boolean).join(', ');
}

export default function MapPicker({ onConfirm, busy = false, initialRegion }) {
  const mapRef = useRef(null);
  const [point, setPoint] = useState(null);
  const [address, setAddress] = useState('');
  const [geocoding, setGeocoding] = useState(false);
  const [query, setQuery] = useState('');
  const [results, setResults] = useState([]);
  const [searching, setSearching] = useState(false);
  const [searchError, setSearchError] = useState('');
  const [mapLayer, setMapLayer] = useState('street');

  const reverseAndSet = async (latitude, longitude) => {
    setGeocoding(true);
    try {
      const r = await api('/geo/reverse', { params: { lat: latitude, lng: longitude }, auth: false, noCache: true });
      if (r && (r.label || r.locality)) {
        setAddress(resultLabel(r) || `${latitude.toFixed(5)}, ${longitude.toFixed(5)}`);
      } else {
        const [fallback] = await Location.reverseGeocodeAsync({ latitude, longitude }).catch(() => []);
        setAddress(fallback
          ? [fallback.name || fallback.street, fallback.city || fallback.subregion || fallback.district, fallback.region, fallback.postalCode]
              .filter(Boolean).join(', ') || `${latitude.toFixed(5)}, ${longitude.toFixed(5)}`
          : `${latitude.toFixed(5)}, ${longitude.toFixed(5)}`);
      }
    } catch {
      setAddress(`${latitude.toFixed(5)}, ${longitude.toFixed(5)}`);
    } finally {
      setGeocoding(false);
    }
  };

  const setPointAndGeocode = (latitude, longitude) => {
    setPoint({ latitude, longitude });
    reverseAndSet(latitude, longitude);
  };

  useEffect(() => {
    const q = query.trim();
    if (q.length < 3) { setResults([]); setSearchError(''); return undefined; }
    const t = setTimeout(async () => {
      setSearching(true);
      setSearchError('');
      try {
        const res = await api('/geo/search', { params: { q, limit: 5 }, auth: false, noCache: true });
        setResults(Array.isArray(res?.results) ? res.results : []);
      } catch (e) {
        setResults([]);
        setSearchError(e?.status === 429
          ? 'Address search is busy — try again in a moment'
          : e?.status === 503
            ? 'Address search is temporarily unavailable'
            : 'Could not search — try the map instead');
      } finally {
        setSearching(false);
      }
    }, 450);
    return () => clearTimeout(t);
  }, [query]);

  const pickResult = (r) => {
    const latitude = Number(r.latitude);
    const longitude = Number(r.longitude);
    setPointAndGeocode(latitude, longitude);
    setQuery('');
    setResults([]);
    setSearchError('');
    mapRef.current?.animateToRegion({ latitude, longitude, latitudeDelta: 0.01, longitudeDelta: 0.01 }, 400);
  };

  const useDeviceLocation = async () => {
    try {
      const { status } = await Location.requestForegroundPermissionsAsync();
      if (status !== 'granted') return;
      const pos = await Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.Balanced });
      const { latitude, longitude } = pos.coords;
      setPointAndGeocode(latitude, longitude);
      mapRef.current?.animateToRegion({ latitude, longitude, latitudeDelta: 0.02, longitudeDelta: 0.02 }, 400);
    } catch { /* user can still tap the map */ }
  };

  const startingRegion = initialRegion || (point ? { ...point, latitudeDelta: 0.01, longitudeDelta: 0.01 } : null);

  return (
    <View style={{ gap: 8 }}>
      <TextInput
        style={styles.search}
        placeholder="Search area, street, landmark or PIN code"
        placeholderTextColor={COLORS.muted}
        value={query}
        onChangeText={setQuery}
        autoCorrect={false}
      />
      {searching && <Text style={styles.hint}>Searching…</Text>}
      {!!searchError && !searching && <Text style={styles.warn}>{searchError}</Text>}
      {results.length > 0 && (
        <View style={styles.results}>
          {results.map((r) => (
            <Pressable key={r.id || `${r.latitude},${r.longitude}`} onPress={() => pickResult(r)} style={styles.resultRow}>
              <Text style={styles.resultText}>{resultLabel(r)}</Text>
            </Pressable>
          ))}
        </View>
      )}

      <View style={styles.mapWrap}>
        <MapView
          ref={mapRef}
          style={styles.map}
          mapType={mapLayer === 'satellite' ? 'hybrid' : 'standard'}
          initialRegion={startingRegion}
          onPress={(e) => setPointAndGeocode(e.nativeEvent.coordinate.latitude, e.nativeEvent.coordinate.longitude)}
        >
          {point && (
            <Marker
              coordinate={point}
              draggable
              onDragEnd={(e) => setPointAndGeocode(e.nativeEvent.coordinate.latitude, e.nativeEvent.coordinate.longitude)}
            />
          )}
        </MapView>
        <View style={styles.layerToggle}>
          <Pressable
            onPress={() => setMapLayer('street')}
            style={[styles.layerBtn, mapLayer === 'street' && styles.layerBtnActive]}
          >
            <Text style={[styles.layerBtnText, mapLayer === 'street' && styles.layerBtnTextActive]}>Map</Text>
          </Pressable>
          <Pressable
            onPress={() => setMapLayer('satellite')}
            style={[styles.layerBtn, mapLayer === 'satellite' && styles.layerBtnActive]}
          >
            <Text style={[styles.layerBtnText, mapLayer === 'satellite' && styles.layerBtnTextActive]}>Satellite</Text>
          </Pressable>
        </View>
      </View>

      <View style={styles.row}>
        <Pressable onPress={useDeviceLocation}><Text style={styles.link}>Use my current location</Text></Pressable>
        <Text style={styles.hint}>{geocoding ? 'Reading address…' : 'Tap the map or drag the pin'}</Text>
      </View>

      {!!address && (
        <View style={styles.addressBox}>
          <Text style={styles.addressLabel}>Selected: </Text>
          <Text style={styles.addressText}>{address}</Text>
        </View>
      )}

      <Pressable
        style={[styles.confirm, (!point || busy) && { opacity: 0.5 }]}
        disabled={!point || busy}
        onPress={() => onConfirm?.({ ...point, address })}
      >
        {busy ? <ActivityIndicator color="#fff" /> : <Text style={styles.confirmText}>Confirm this location</Text>}
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  search: {
    height: 44, borderRadius: 10, borderWidth: 1, borderColor: COLORS.line,
    backgroundColor: '#fff', paddingHorizontal: 12, fontSize: 14, color: COLORS.ink,
  },
  results: {
    borderRadius: 10, borderWidth: 1, borderColor: COLORS.line, backgroundColor: '#fff',
    maxHeight: 180, overflow: 'hidden',
  },
  resultRow: { paddingHorizontal: 12, paddingVertical: 10, borderBottomWidth: StyleSheet.hairlineWidth, borderBottomColor: COLORS.line },
  resultText: { fontSize: 13, color: COLORS.ink },
  mapWrap: { position: 'relative', borderRadius: 10, overflow: 'hidden' },
  map: { height: 280 },
  layerToggle: {
    position: 'absolute', top: 10, right: 10, flexDirection: 'row',
    backgroundColor: 'rgba(255,255,255,0.95)', borderRadius: 8, padding: 2,
    borderWidth: 1, borderColor: 'rgba(0,0,0,0.12)',
  },
  layerBtn: { paddingHorizontal: 10, paddingVertical: 5, borderRadius: 6 },
  layerBtnActive: { backgroundColor: COLORS.brand },
  layerBtnText: { fontSize: 12, fontWeight: '600', color: COLORS.ink },
  layerBtnTextActive: { color: '#fff' },
  row: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 8 },
  link: { color: COLORS.brand, fontWeight: '600', fontSize: 13 },
  hint: { color: COLORS.muted, fontSize: 11, flexShrink: 1, textAlign: 'right' },
  warn: { color: COLORS.warning, fontSize: 12 },
  addressBox: { backgroundColor: COLORS.canvas, borderRadius: 10, padding: 10 },
  addressLabel: { fontWeight: '700', color: COLORS.ink, fontSize: 13 },
  addressText: { color: COLORS.ink, fontSize: 13, marginTop: 2 },
  confirm: {
    height: 46, borderRadius: 10, backgroundColor: COLORS.brand,
    alignItems: 'center', justifyContent: 'center',
  },
  confirmText: { color: '#fff', fontWeight: '700', fontSize: 15 },
});
