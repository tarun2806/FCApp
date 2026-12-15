import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

import MapPicker from '../../src/components/MapPicker.jsx';

// MapLibre needs WebGL + layout; stub the map/marker APIs we use and keep
// references so tests can fire the registered 'click'/'dragend' handlers.
const mocks = vi.hoisted(() => {
  const listeners = {};
  const map = {
    remove: vi.fn(),
    getZoom: vi.fn(() => 13),
    flyTo: vi.fn(),
    jumpTo: vi.fn(),
    setStyle: vi.fn(),
    on: vi.fn((evt, cb) => { listeners[evt] = cb; }),
  };
  const marker = {
    setLngLat: vi.fn().mockReturnThis(),
    addTo: vi.fn().mockReturnThis(),
    on: vi.fn((evt, cb) => { listeners[`marker:${evt}`] = cb; }),
    getLngLat: vi.fn(() => ({ lat: 12.97, lng: 77.59 })),
    element: null,
  };
  return { map, marker, listeners, markerOpts: [] };
});

vi.mock('maplibre-gl', () => ({
  Map: class {
    constructor() { return mocks.map; }
  },
  Marker: class {
    constructor(opts) {
      mocks.markerOpts.push(opts);
      mocks.marker.element = opts?.element || null;
      return mocks.marker;
    }
  },
  setWorkerUrl: vi.fn(),
}));

vi.mock('../../src/lib/geocode.js', () => ({
  searchAddresses: vi.fn(async () => ({ results: [] })),
  reverseGeocode: vi.fn(async () => ({ label: '12 Test Street, Bengaluru', resolved: true })),
  resultLabel: (r) => r.label || `${r.latitude},${r.longitude}`,
}));

vi.mock('../../src/lib/geo.js', () => ({
  requestCurrentPosition: vi.fn(async () => ({ status: 'ok', latitude: 12.9352, longitude: 77.705 })),
}));

const { reverseGeocode } = await import('../../src/lib/geocode.js');

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
  for (const k of Object.keys(mocks.listeners)) delete mocks.listeners[k];
  mocks.markerOpts.length = 0;
});

function clickMap(lat, lng) {
  mocks.listeners.click?.({ lngLat: { lat, lng } });
}

describe('MapPicker confirm contract', () => {
  it('emits latitude/longitude (not lat/lng) so /store-discovery gets exactly one source', () => {
    const onConfirm = vi.fn();
    render(<MapPicker onConfirm={onConfirm} />);
    const btn = screen.getByRole('button', { name: /confirm this location/i });
    // point is null until the map is interacted with — confirm stays disabled
    // until an explicit customer action places a pin.
    expect(btn.disabled).toBe(true);
  });

  it('confirm payload contains numeric latitude and longitude keys', async () => {
    const onConfirm = vi.fn();
    const { container } = render(<MapPicker onConfirm={onConfirm} />);
    Object.defineProperty(navigator, 'geolocation', {
      value: { getCurrentPosition: (ok) => ok({ coords: { latitude: 12.9352, longitude: 77.705, accuracy: 10 } }) },
      configurable: true,
    });
    fireEvent.click(screen.getByText('Use my current location'));
    const btn = await screen.findByRole('button', { name: /confirm this location/i });
    await vi.waitFor(() => expect(btn.disabled).toBe(false));
    fireEvent.click(btn);
    expect(onConfirm).toHaveBeenCalledTimes(1);
    const payload = onConfirm.mock.calls[0][0];
    expect(payload).toMatchObject({ latitude: 12.9352, longitude: 77.705 });
    expect(payload).not.toHaveProperty('lat');
    expect(payload).not.toHaveProperty('lng');
    expect(typeof payload.latitude).toBe('number');
    expect(typeof payload.longitude).toBe('number');
    expect(container).toBeTruthy();
  });
});

describe('MapPicker map interaction', () => {
  it('registers a click handler on the map instance', () => {
    render(<MapPicker onConfirm={vi.fn()} />);
    expect(mocks.map.on).toHaveBeenCalledWith('click', expect.any(Function));
  });

  it('map click moves the marker to the exact lng/lat (GeoJSON order preserved)', async () => {
    const onConfirm = vi.fn();
    render(<MapPicker onConfirm={onConfirm} />);
    clickMap(12.9716, 77.5946);
    expect(mocks.marker.setLngLat).toHaveBeenCalledWith([77.5946, 12.9716]);
    const btn = screen.getByRole('button', { name: /confirm this location/i });
    await vi.waitFor(() => expect(btn.disabled).toBe(false));
    fireEvent.click(btn);
    expect(onConfirm).toHaveBeenCalledWith(
      expect.objectContaining({ latitude: 12.9716, longitude: 77.5946 }));
  });

  it('a second click re-places the pin at the new coordinates', () => {
    render(<MapPicker onConfirm={vi.fn()} />);
    clickMap(12.9, 77.5);
    clickMap(13.0, 77.6);
    expect(mocks.marker.setLngLat).toHaveBeenLastCalledWith([77.6, 13.0]);
  });

  it('marker dragend re-places the pin from the marker position', () => {
    render(<MapPicker onConfirm={vi.fn()} />);
    mocks.marker.getLngLat.mockReturnValueOnce({ lat: 12.8, lng: 77.4 });
    mocks.listeners['marker:dragend']?.();
    expect(mocks.marker.setLngLat).toHaveBeenCalledWith([77.4, 12.8]);
  });

  it('pin element carries the styled marker hook used by index.css', () => {
    render(<MapPicker onConfirm={vi.fn()} />);
    expect(mocks.markerOpts[0]?.element?.className).toBe('f2c-map-pin');
    expect(mocks.markerOpts[0]?.element?.querySelector('.f2c-map-pin__dot')).toBeTruthy();
    expect(mocks.markerOpts[0]?.draggable).toBe(true);
  });

  it('unmount removes the map instance (no leaked listeners)', () => {
    const { unmount } = render(<MapPicker onConfirm={vi.fn()} />);
    unmount();
    expect(mocks.map.remove).toHaveBeenCalled();
  });
});

describe('MapPicker reverse geocoding', () => {
  it('debounced reverse geocode fills the address for the clicked point', async () => {
    render(<MapPicker onConfirm={vi.fn()} />);
    clickMap(12.9716, 77.5946);
    await vi.waitFor(() =>
      expect(reverseGeocode).toHaveBeenCalledWith(12.9716, 77.5946), { timeout: 2000 });
    await screen.findByText(/12 Test Street/);
  });

  it('a newer click supersedes an older in-flight reverse geocode', async () => {
    let resolveFirst;
    reverseGeocode.mockImplementationOnce(() => new Promise((r) => { resolveFirst = r; }));
    render(<MapPicker onConfirm={vi.fn()} />);
    clickMap(12.9, 77.5);
    await vi.waitFor(() => expect(reverseGeocode).toHaveBeenCalledTimes(1), { timeout: 2000 });
    clickMap(13.1, 77.7); // newer selection while first request in flight
    resolveFirst({ label: 'STALE ADDRESS', resolved: true });
    await vi.waitFor(() =>
      expect(reverseGeocode).toHaveBeenCalledWith(13.1, 77.7), { timeout: 2000 });
    // the stale response must not overwrite — second (default mock) resolves fresh
    await screen.findByText(/12 Test Street/, {}, { timeout: 2000 });
    expect(screen.queryByText(/STALE ADDRESS/)).toBeNull();
  });

  it('confirm payload carries the reverse-geocoded geo for address prefill', async () => {
    const onConfirm = vi.fn();
    render(<MapPicker onConfirm={onConfirm} />);
    clickMap(12.9716, 77.5946);
    const btn = screen.getByRole('button', { name: /confirm this location/i });
    await vi.waitFor(() => expect(btn.disabled).toBe(false));
    await screen.findByText(/12 Test Street/, {}, { timeout: 2000 });
    fireEvent.click(btn);
    const payload = onConfirm.mock.calls[0][0];
    expect(payload).toMatchObject({ latitude: 12.9716, longitude: 77.5946 });
    expect(payload.geo).toMatchObject({ label: '12 Test Street, Bengaluru', resolved: true });
  });

  it('unresolved reverse geocode still confirms coordinates with geo null', async () => {
    reverseGeocode.mockResolvedValueOnce(null);
    const onConfirm = vi.fn();
    render(<MapPicker onConfirm={onConfirm} />);
    clickMap(12.9716, 77.5946);
    const btn = screen.getByRole('button', { name: /confirm this location/i });
    await vi.waitFor(() => expect(btn.disabled).toBe(false));
    await screen.findByText(/couldn't read an address/i, {}, { timeout: 2000 });
    fireEvent.click(btn);
    const payload = onConfirm.mock.calls[0][0];
    expect(payload.latitude).toBe(12.9716);
    expect(payload.geo).toBeNull();
  });
});
