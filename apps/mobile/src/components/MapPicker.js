import React, { useEffect, useMemo, useRef, useState } from 'react';
import { ActivityIndicator, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { WebView } from 'react-native-webview';
import * as Location from 'expo-location';

import { api } from '../lib/api';
import { COLORS } from '../lib/format';

/**
 * Interactive open-source delivery-location picker (Leaflet + OpenStreetMap / Esri tiles).
 *
 * Uses open-source OSM street tiles and Esri satellite tiles inside WebView — no Google Maps
 * SDK, API key, or billing required. All geocoding routes through the backend proxy
 * (`GET /geo/search`, `GET /geo/reverse`) so provider keys and rate limits stay server-side.
 */

const DEFAULT_CENTER = { latitude: 12.9116, longitude: 77.6389 }; // Bengaluru F2C service area

function resultLabel(r) {
  if (r.label) return r.label;
  return [r.locality, r.city, r.state, r.pincode].filter(Boolean).join(', ');
}

function buildMapHtml(center) {
  return `<!DOCTYPE html>
<html>
<head>
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
  <style>
    html, body, #map { margin: 0; padding: 0; width: 100%; height: 100%; background: #FAF8F0; }
    .leaflet-control-attribution { font-size: 9px; }
  </style>
</head>
<body>
  <div id="map"></div>
  <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
  <script>
    (function () {
      var street = L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom: 19,
        attribution: '&copy; OpenStreetMap'
      });
      var satellite = L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}', {
        maxZoom: 19,
        attribution: '&copy; Esri'
      });
      var map = L.map('map', {
        center: [${center.latitude}, ${center.longitude}],
        zoom: 14,
        layers: [street],
        zoomControl: true
      });
      var marker = null;

      function emit(lat, lng) {
        if (window.ReactNativeWebView) {
          window.ReactNativeWebView.postMessage(JSON.stringify({ type: 'pick', latitude: lat, longitude: lng }));
        }
      }

      function setPin(lat, lng, pan) {
        if (!marker) {
          marker = L.marker([lat, lng], { draggable: true }).addTo(map);
          marker.on('dragend', function () {
            var pos = marker.getLatLng();
            emit(pos.lat, pos.lng);
          });
        } else {
          marker.setLatLng([lat, lng]);
        }
        if (pan) {
          map.setView([lat, lng], Math.max(map.getZoom(), 15), { animate: true });
        }
      }

      map.on('click', function (e) {
        setPin(e.latlng.lat, e.latlng.lng, false);
        emit(e.latlng.lat, e.latlng.lng);
      });

      window.__f2cMap = {
        setPin: function (lat, lng, pan) { setPin(lat, lng, !!pan); },
        setLayer: function (mode) {
          if (mode === 'satellite') {
            if (map.hasLayer(street)) map.removeLayer(street);
            if (!map.hasLayer(satellite)) satellite.addTo(map);
          } else {
            if (map.hasLayer(satellite)) map.removeLayer(satellite);
            if (!map.hasLayer(street)) street.addTo(map);
          }
        }
      };
    })();
  </script>
</body>
</html>`;
}

export default function MapPicker({ onConfirm, busy = false, initialRegion }) {
  const webRef = useRef(null);
  const [point, setPoint] = useState(null);
  const [address, setAddress] = useState('');
  const [geocoding, setGeocoding] = useState(false);
  const [query, setQuery] = useState('');
  const [results, setResults] = useState([]);
  const [searching, setSearching] = useState(false);
  const [searchError, setSearchError] = useState('');
  const [mapLayer, setMapLayer] = useState('street');
  const [mapError, setMapError] = useState(false);

  const initialCenter = useMemo(
    () => (initialRegion?.latitude && initialRegion?.longitude
      ? { latitude: initialRegion.latitude, longitude: initialRegion.longitude }
      : DEFAULT_CENTER),
    [initialRegion?.latitude, initialRegion?.longitude],
  );
  const mapHtml = useMemo(() => buildMapHtml(initialCenter), [initialCenter]);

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

  const setPointAndGeocode = (latitude, longitude, pan = false) => {
    setPoint({ latitude, longitude });
    if (pan) {
      webRef.current?.injectJavaScript(`window.__f2cMap && window.__f2cMap.setPin(${latitude}, ${longitude}, true); true;`);
    }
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
    setPointAndGeocode(latitude, longitude, true);
    setQuery('');
    setResults([]);
    setSearchError('');
  };

  const switchLayer = (mode) => {
    setMapLayer(mode);
    webRef.current?.injectJavaScript(`window.__f2cMap && window.__f2cMap.setLayer(${JSON.stringify(mode)}); true;`);
  };

  const useDeviceLocation = async () => {
    try {
      const { status } = await Location.requestForegroundPermissionsAsync();
      if (status !== 'granted') return;
      const pos = await Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.Balanced });
      const { latitude, longitude } = pos.coords;
      setPointAndGeocode(latitude, longitude, true);
    } catch { /* user can still tap the map or enter address manually */ }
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
        {mapError ? (
          <View style={styles.mapFallback}>
            <Text style={styles.addressLabel}>Map tiles unavailable</Text>
            <Text style={styles.hint}>Use the address search above, current location, or manual address entry.</Text>
          </View>
        ) : (
          <WebView
            ref={webRef}
            source={{ html: mapHtml }}
            style={styles.map}
            javaScriptEnabled
            domStorageEnabled
            originWhitelist={['*']}
            onError={() => setMapError(true)}
            onMessage={(event) => {
              try {
                const msg = JSON.parse(event.nativeEvent.data);
                if (msg?.type === 'pick' && Number.isFinite(msg.latitude) && Number.isFinite(msg.longitude)) {
                  setPointAndGeocode(msg.latitude, msg.longitude, false);
                }
              } catch { /* ignore malformed bridge message */ }
            }}
          />
        )}
        <View style={styles.layerToggle}>
          <Pressable
            onPress={() => switchLayer('street')}
            style={[styles.layerBtn, mapLayer === 'street' && styles.layerBtnActive]}
          >
            <Text style={[styles.layerBtnText, mapLayer === 'street' && styles.layerBtnTextActive]}>Map</Text>
          </Pressable>
          <Pressable
            onPress={() => switchLayer('satellite')}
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
  mapWrap: { position: 'relative', borderRadius: 10, overflow: 'hidden', borderWidth: 1, borderColor: COLORS.line },
  map: { height: 280, backgroundColor: '#FAF8F0' },
  mapFallback: { height: 280, backgroundColor: COLORS.canvas, alignItems: 'center', justifyContent: 'center', padding: 20, gap: 6 },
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
