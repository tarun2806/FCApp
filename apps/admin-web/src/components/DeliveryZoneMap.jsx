import { useEffect, useRef, useState } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';

import { MapLayerToggle, applyLeafletBaseLayers } from '../lib/mapConfig.jsx';

// Neutral all-India viewport used only when no outlet location is confirmed —
// never a stand-in for the physical store position.
const INDIA_CENTER = [22.5937, 78.9629];
const PALETTE = ['#1b7a43', '#2563eb', '#b45309', '#7c3aed', '#dc2626', '#0891b2'];

const dotIcon = L.divIcon({
  className: 'f2c-draw-vertex',
  html: '<span style="display:block;width:10px;height:10px;border-radius:50%;background:#1b7a43;border:2px solid #fff;box-shadow:0 1px 3px rgba(0,0,0,.4)"></span>',
  iconSize: [10, 10],
  iconAnchor: [5, 5],
});

function zoneStyle(i, active) {
  const color = PALETTE[i % PALETTE.length];
  return {
    color, weight: 2, fillColor: color, fillOpacity: active ? 0.18 : 0.05,
    dashArray: active ? null : '6 4',
  };
}

/**
 * Leaflet map for admin delivery-zone management.
 * - Renders each zone's GeoJSON polygon in a distinct color.
 * - `drawing` mode: map clicks append vertices (shown as dots + live line);
 *   the page calls finish via the exposed onFinishDraw button inside the map.
 * - `draft` vertices render as a preview polygon while editing.
 */
export default function DeliveryZoneMap({ center, zones = [], otherZones = [], draft = [], drawing = false,
                                         editingZoneId = null, onVertex, onMoveVertex = null,
                                         onRemoveVertex = null, onFinishDraw, storeMarker = null,
                                         storeMarkers = [],
                                         radiusGuideKm = null,
                                         testMode = false, onTestPoint = null, testPoint = null,
                                         zoom = 13 }) {
  const elRef = useRef(null);
  const mapRef = useRef(null);
  const baseLayersRef = useRef([]);
  const [mapLayer, setMapLayer] = useState('street');
  const layersRef = useRef({ zones: L.layerGroup(), guide: L.layerGroup(), draft: L.layerGroup(), store: L.layerGroup(), test: L.layerGroup() });
  const drawingRef = useRef(drawing);
  const testModeRef = useRef(testMode);
  const onVertexRef = useRef(onVertex);
  const onMoveVertexRef = useRef(onMoveVertex);
  const onRemoveVertexRef = useRef(onRemoveVertex);
  const onFinishRef = useRef(onFinishDraw);
  const onTestPointRef = useRef(onTestPoint);
  drawingRef.current = drawing;
  testModeRef.current = testMode;
  onVertexRef.current = onVertex;
  onMoveVertexRef.current = onMoveVertex;
  onRemoveVertexRef.current = onRemoveVertex;
  onFinishRef.current = onFinishDraw;
  onTestPointRef.current = onTestPoint;

  // init once
  useEffect(() => {
    if (mapRef.current || !elRef.current) return undefined;
    const c = center || INDIA_CENTER;
    const map = L.map(elRef.current).setView(c, zoom);
    applyLeafletBaseLayers(L, map, mapLayer, baseLayersRef);
    Object.values(layersRef.current).forEach((l) => l.addTo(map));
    map.on('click', (e) => {
      if (testModeRef.current) {
        onTestPointRef.current?.({ lat: e.latlng.lat, lng: e.latlng.lng });
      } else if (drawingRef.current) {
        onVertexRef.current?.({ lat: e.latlng.lat, lng: e.latlng.lng });
      }
    });
    mapRef.current = map;
    return () => {
      map.remove();
      mapRef.current = null;
      baseLayersRef.current = [];
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (!mapRef.current) return;
    applyLeafletBaseLayers(L, mapRef.current, mapLayer, baseLayersRef);
  }, [mapLayer]);

  // recenter when outlet changes
  useEffect(() => {
    if (!mapRef.current) return;
    const c = center || INDIA_CENTER;
    mapRef.current.setView(c, zoom);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [center?.[0], center?.[1], zoom]);

  // store marker(s)
  useEffect(() => {
    const g = layersRef.current.store;
    g.clearLayers();
    const markers = storeMarkers.length > 0
      ? storeMarkers
      : (storeMarker ? [{ id: 'current', name: 'Outlet location', lat: storeMarker[0], lng: storeMarker[1] }] : []);
    markers.forEach((m) => {
      L.marker([m.lat, m.lng], {
        icon: L.divIcon({
          className: 'f2c-store',
          html: '<span style="display:block;width:14px;height:14px;border-radius:50%;background:#b45309;border:3px solid #fff;box-shadow:0 2px 5px rgba(0,0,0,.4)"></span>',
          iconSize: [14, 14], iconAnchor: [7, 7],
        }),
      }).addTo(g).bindTooltip(m.name || 'Outlet location');
    });
  }, [storeMarker?.[0], storeMarker?.[1], storeMarkers]);

  // radius guide ring
  useEffect(() => {
    const g = layersRef.current.guide;
    g.clearLayers();
    const km = Number(radiusGuideKm);
    if (storeMarker && Number.isFinite(km) && km > 0) {
      L.circle(storeMarker, {
        radius: km * 1000,
        color: '#2563eb',
        weight: 1.5,
        dashArray: '6 4',
        fillColor: '#2563eb',
        fillOpacity: 0.04,
        interactive: false,
      }).addTo(g);
    }
  }, [storeMarker?.[0], storeMarker?.[1], radiusGuideKm]);

  // zone polygons
  useEffect(() => {
    const g = layersRef.current.zones;
    g.clearLayers();
    otherZones.forEach((z) => {
      try {
        const geo = typeof z.boundary === 'string' ? JSON.parse(z.boundary) : z.boundary;
        const ring = geo?.coordinates?.[0];
        if (!Array.isArray(ring)) return;
        const latlngs = ring.map(([lng, lat]) => [lat, lng]);
        const poly = L.polygon(latlngs, {
          color: '#64748b', weight: 1.5, fillColor: '#64748b', fillOpacity: 0.08, dashArray: '4 4',
        }).addTo(g);
        poly.bindTooltip(`${z.storeName ? `${z.storeName} — ` : ''}${z.name} (other outlet)`);
      } catch { /* skip malformed */ }
    });
    zones.forEach((z, i) => {
      if (editingZoneId != null && z.id === editingZoneId) return;
      try {
        const geo = typeof z.boundary === 'string' ? JSON.parse(z.boundary) : z.boundary;
        const ring = geo?.coordinates?.[0];
        if (!Array.isArray(ring)) return;
        const latlngs = ring.map(([lng, lat]) => [lat, lng]);
        const colorIdx = z.colorIndex != null ? z.colorIndex : i;
        const poly = L.polygon(latlngs, zoneStyle(colorIdx, z.active !== false)).addTo(g);
        const label = z.storeName ? `${z.storeName} — ${z.name}` : z.name;
        poly.bindTooltip(`${label}${z.active === false ? ' (disabled)' : ''}`);
      } catch { /* skip malformed */ }
    });
    if ((zones.length > 0 || otherZones.length > 0) && mapRef.current && editingZoneId == null) {
      const all = g.getLayers().flatMap((p) => p.getLatLngs()[0] || []);
      if (all.length) mapRef.current.fitBounds(L.latLngBounds(all).pad(0.15));
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [zones, otherZones, editingZoneId]);

  // draft vertices (draggable corners + right-click to remove)
  useEffect(() => {
    const g = layersRef.current.draft;
    g.clearLayers();
    draft.forEach((p, idx) => {
      const marker = L.marker([p.lat, p.lng], {
        icon: dotIcon,
        draggable: Boolean(onMoveVertexRef.current),
        zIndexOffset: 1000,
      }).addTo(g);
      if (onMoveVertexRef.current) {
        marker.on('dragend', (ev) => {
          const ll = ev.target.getLatLng();
          onMoveVertexRef.current?.(idx, { lat: ll.lat, lng: ll.lng });
        });
      }
      if (onRemoveVertexRef.current) {
        marker.on('contextmenu', (ev) => {
          L.DomEvent.stop(ev);
          onRemoveVertexRef.current?.(idx);
        });
      }
    });
    if (draft.length >= 2) {
      const line = L.polyline(draft.map((p) => [p.lat, p.lng]), { color: '#1b7a43', weight: 2, dashArray: '5 4' }).addTo(g);
      if (draft.length >= 3) {
        L.polygon(draft.map((p) => [p.lat, p.lng]), { color: '#1b7a43', weight: 2, fillOpacity: 0.15 }).addTo(g);
      }
      void line;
    }
  }, [draft]);

  // test-point marker
  useEffect(() => {
    const g = layersRef.current.test;
    g.clearLayers();
    if (testPoint) {
      L.marker([testPoint.lat, testPoint.lng], {
        icon: L.divIcon({
          className: 'f2c-test-point',
          html: '<span style="display:block;width:14px;height:14px;border-radius:50%;background:#2563eb;border:3px solid #fff;box-shadow:0 2px 5px rgba(0,0,0,.4)"></span>',
          iconSize: [14, 14], iconAnchor: [7, 7],
        }),
      }).addTo(g).bindTooltip('Test point');
    }
  }, [testPoint?.lat, testPoint?.lng]);

  // finish-draw floating button
  useEffect(() => {
    if (!mapRef.current) return;
    const map = mapRef.current;
    let btn = null;
    const render = () => {
      const el = map.getContainer().querySelector('.f2c-finish-draw');
      if (el) el.remove();
      if (!drawing) return;
      btn = L.DomUtil.create('button', 'f2c-finish-draw');
      btn.type = 'button';
      btn.textContent = `Finish zone (${draft.length} pts)`;
      btn.style.cssText = 'position:absolute;z-index:1000;top:10px;left:50%;transform:translateX(-50%);background:#1b7a43;color:#fff;border:0;border-radius:8px;padding:8px 14px;font:600 13px system-ui;cursor:pointer;box-shadow:0 2px 8px rgba(0,0,0,.3)';
      btn.onclick = (e) => { L.DomEvent.stop(e); onFinishRef.current?.(); };
      map.getContainer().appendChild(btn);
    };
    render();
    return () => { if (btn) btn.remove(); };
  }, [drawing, draft.length]);

  return (
    <div className="relative h-[420px] w-full overflow-hidden rounded-md border border-line">
      <div ref={elRef} className="h-full w-full" />
      <MapLayerToggle value={mapLayer} onChange={setMapLayer} />
    </div>
  );
}
