import React, { useEffect, useRef, useState } from 'react';
import { ActivityIndicator, FlatList, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import MapView, { Marker } from 'react-native-maps';
import * as Location from 'expo-location';

import { COLORS } from '../lib/format';

const BENGALURU = { latitude: 12.9716, longitude: 77.5946, latitudeDelta: 0.08, longitudeDelta: 0.08 };
const NOMINATIM = 'https://nominatim.openstreetmap.org';

async function searchNominatim(q) {
  const url = `${NOMINATIM}/search?format=jsonv2&countrycodes=in&limit=5&addressdetails=1&q=${encodeURIComponent(q)}`;
  const res = await fetch(url, { headers: { Accept: 'application/json' } });
  if (!res.ok) return [];
  return res.json();
}

function resultLabel(r) {
  const a = r.address || {};
  return [a.road || a.suburb, a.city || a.town || a.village || a.county, a.state, a.postcode]
    .filter(Boolean).join(', ') || r.display_name;
}

/**
 * Interactive delivery-location picker: tap/drag the pin or search an
 * address; onConfirm returns { latitude, longitude, address } for
 * /store-discovery. Same rules as the web MapPicker — provider-agnostic
 * seam for a future Google Maps swap.
 */
export default function MapPicker({ onConfirm, busy = false }) {
  const mapRef = useRef(null);
  const [point, setPoint] = useState(null); // {latitude, longitude}
  const [address, setAddress] = useState('');
  const [geocoding, setGeocoding] = useState(false);
  const [query, setQuery] = useState('');
  const [results, setResults] = useState([]);
  const [searching, setSearching] = useState(false);

  const reverseAndSet = async (latitude, longitude) => {
    setGeocoding(true);
    try {
      const [r] = await Location.reverseGeocodeAsync({ latitude, longitude });
      setAddress(r ? [r.name || r.street, r.city || r.subregion || r.district, r.region, r.postalCode]
        .filter(Boolean).join(', ') || `${latitude.toFixed(5)}, ${longitude.toFixed(5)}`
        : `${latitude.toFixed(5)}, ${longitude.toFixed(5)}`);
    } catch {
      setAddress(`${latitude.toFixed(5)}, ${longitude.toFixed(5)}`);
    } finally {
      setGeocoding(false);
    }
  };

  const setPointAndGeocode = (latitude, longitude) => {
    const p = { latitude, longitude };
    setPoint(p);
    reverseAndSet(latitude, longitude);
  };

  // debounced search
  useEffect(() => {
    const q = query.trim();
    if (q.length < 3) { setResults([]); return undefined; }
    const t = setTimeout(async () => {
      setSearching(true);
      try { setResults(await searchNominatim(q)); }
      catch { setResults([]); }
      finally { setSearching(false); }
    }, 450);
    return () => clearTimeout(t);
  }, [query]);

  const pickResult = (r) => {
    const latitude = parseFloat(r.lat), longitude = parseFloat(r.lon);
    setPointAndGeocode(latitude, longitude);
    setQuery(''); setResults([]);
    mapRef.current?.animateToRegion({
      latitude, longitude, latitudeDelta: 0.01, longitudeDelta: 0.01,
    }, 400);
  };

  const useDeviceLocation = async () => {
    try {
      const { status } = await Location.requestForegroundPermissionsAsync();
      if (status !== 'granted') return;
      const pos = await Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.Balanced });
      const { latitude, longitude } = pos.coords;
      setPointAndGeocode(latitude, longitude);
      mapRef.current?.animateToRegion({
        latitude, longitude, latitudeDelta: 0.02, longitudeDelta: 0.02,
      }, 400);
    } catch { /* user can still tap the map */ }
  };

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
      {results.length > 0 && (
        <View style={styles.results}>
          {results.map((r) => (
            <Pressable key={r.place_id} onPress={() => pickResult(r)} style={styles.resultRow}>
              <Text style={styles.resultText}>{resultLabel(r)}</Text>
            </Pressable>
          ))}
        </View>
      )}
      {searching && <Text style={styles.hint}>Searching…</Text>}

      <MapView
        ref={mapRef}
        style={styles.map}
        initialRegion={point || BENGALURU}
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
  map: { height: 280, borderRadius: 10, overflow: 'hidden' },
  row: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 8 },
  link: { color: COLORS.brand, fontWeight: '600', fontSize: 13 },
  hint: { color: COLORS.muted, fontSize: 11, flexShrink: 1, textAlign: 'right' },
  addressBox: { backgroundColor: COLORS.canvas, borderRadius: 10, padding: 10 },
  addressLabel: { fontWeight: '700', color: COLORS.ink, fontSize: 13 },
  addressText: { color: COLORS.ink, fontSize: 13, marginTop: 2 },
  confirm: {
    height: 46, borderRadius: 10, backgroundColor: COLORS.brand,
    alignItems: 'center', justifyContent: 'center',
  },
  confirmText: { color: '#fff', fontWeight: '700', fontSize: 15 },
});
