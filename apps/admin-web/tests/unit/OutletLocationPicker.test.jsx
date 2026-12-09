import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';

import OutletLocationPicker from '../../src/components/OutletLocationPicker.jsx';
import { searchNominatim, GeocodeError } from '../../src/lib/geocode.js';

vi.mock('../../src/lib/geocode.js', async (importOriginal) => {
  const actual = await importOriginal();
  return { ...actual, searchNominatim: vi.fn() };
});

// jsdom has no Leaflet/DOM layout — mock the map and expose the event
// handlers + instances so tests can simulate clicks, drags and search picks.
const leafletState = { maps: [], markers: [], mapHandlers: {}, markerHandlers: {} };

vi.mock('leaflet', () => ({
  default: {
    divIcon: (opts) => opts,
    map: () => {
      const m = {
        setView: vi.fn(() => m),
        on: vi.fn((ev, cb) => { leafletState.mapHandlers[ev] = cb; return m; }),
        flyTo: vi.fn(() => m),
        invalidateSize: vi.fn(),
        remove: vi.fn(),
      };
      leafletState.maps.push(m);
      return m;
    },
    tileLayer: () => ({ addTo: vi.fn() }),
    marker: (latlng) => {
      const mk = {
        latlng,
        addTo: vi.fn(function addTo() { return this; }),
        on: vi.fn((ev, cb) => { leafletState.markerHandlers[ev] = cb; return mk; }),
        setLatLng: vi.fn((ll) => { mk.latlng = ll; return mk; }),
        getLatLng: vi.fn(() => ({ lat: mk.latlng[0], lng: mk.latlng[1] })),
      };
      leafletState.markers.push(mk);
      return mk;
    },
  },
}));

if (typeof globalThis.requestAnimationFrame !== 'function') {
  globalThis.requestAnimationFrame = (cb) => setTimeout(cb, 0);
}

const INITIAL = { latitude: 12.9116, longitude: 77.6474 };

function renderPicker(props = {}) {
  const onConfirm = vi.fn().mockResolvedValue({});
  const onClose = vi.fn();
  render(
    <OutletLocationPicker open onClose={onClose} onConfirm={onConfirm}
      initial={INITIAL} {...props} />,
  );
  return { onConfirm, onClose };
}

function mapClick(lat, lng) {
  act(() => leafletState.mapHandlers.click({ latlng: { lat, lng } }));
}

function markerDrag(lat, lng) {
  const mk = leafletState.markers.at(-1);
  mk.latlng = [lat, lng];
  act(() => leafletState.markerHandlers.dragend());
}

beforeEach(() => {
  leafletState.maps.length = 0;
  leafletState.markers.length = 0;
  leafletState.mapHandlers = {};
  leafletState.markerHandlers = {};
  searchNominatim.mockReset();
});
afterEach(cleanup);

test('opens centered on saved coords with marker and live readout', async () => {
  renderPicker();
  const map = leafletState.maps[0];
  expect(map.setView).toHaveBeenCalledWith([12.9116, 77.6474], 17);
  expect(leafletState.markers).toHaveLength(1);
  expect(await screen.findByText(/12\.911600, 77\.647400/)).toBeTruthy();
  // modal-open resize fix
  await waitFor(() => expect(map.invalidateSize).toHaveBeenCalled());
});

test('invalid saved coordinates are flagged and ignored, never substituted', async () => {
  renderPicker({ initial: { latitude: 999, longitude: 77.6 } });
  expect(await screen.findByText(/saved coordinates are invalid/i)).toBeTruthy();
  // India fallback view, no marker, confirm disabled
  expect(leafletState.maps[0].setView).toHaveBeenCalledWith([22.5937, 78.9629], 5);
  expect(leafletState.markers).toHaveLength(0);
  expect(screen.getByRole('button', { name: 'Confirm location' }).disabled).toBe(true);
});

test('map click stages a temporary position and confirm persists it', async () => {
  const { onConfirm, onClose } = renderPicker();
  mapClick(12.955, 77.570);
  expect(await screen.findByText(/12\.955000, 77\.570000/)).toBeTruthy();
  expect(leafletState.markers.at(-1).setLatLng).toHaveBeenCalledWith([12.955, 77.57]);

  fireEvent.click(screen.getByRole('button', { name: 'Confirm location' }));
  await waitFor(() => expect(onConfirm).toHaveBeenCalledWith(12.955, 77.57));
  await waitFor(() => expect(onClose).toHaveBeenCalled());
});

test('marker drag updates the displayed coordinates', async () => {
  renderPicker();
  markerDrag(13.01, 78.02);
  expect(await screen.findByText(/13\.010000, 78\.020000/)).toBeTruthy();
});

test('search results populate list and picking one moves marker + view', async () => {
  searchNominatim.mockResolvedValue([
    { place_id: 1, lat: '12.9', lon: '77.6', display_name: 'HSR Layout, Bengaluru',
      address: { suburb: 'HSR Layout', city: 'Bengaluru' } },
  ]);
  renderPicker();
  fireEvent.change(screen.getByPlaceholderText(/Search address/), { target: { value: 'hsr' } });
  fireEvent.click(screen.getByRole('button', { name: 'Search' }));
  const item = await screen.findByText('HSR Layout, Bengaluru');
  fireEvent.click(item);
  expect(leafletState.maps[0].flyTo).toHaveBeenCalledWith([12.9, 77.6], 17, expect.anything());
  expect(await screen.findByText(/12\.900000, 77\.600000/)).toBeTruthy();
});

test('empty search results show a no-results message, manual pick still works', async () => {
  searchNominatim.mockResolvedValue([]);
  renderPicker();
  fireEvent.change(screen.getByPlaceholderText(/Search address/), { target: { value: 'nowhere' } });
  fireEvent.click(screen.getByRole('button', { name: 'Search' }));
  expect(await screen.findByText(/No places found/)).toBeTruthy();
  mapClick(12.5, 77.5);
  expect(await screen.findByText(/12\.500000, 77\.500000/)).toBeTruthy();
});

test.each([
  ['rate-limit', /rate limiting/i],
  ['unavailable', /unavailable/i],
  ['network', /Could not reach/i],
  ['invalid', /unexpected response/i],
])('search failure kind=%s shows a distinct message and keeps map usable', async (kind, pattern) => {
  searchNominatim.mockRejectedValue(new GeocodeError(kind, 'boom'));
  renderPicker();
  fireEvent.change(screen.getByPlaceholderText(/Search address/), { target: { value: 'x' } });
  fireEvent.click(screen.getByRole('button', { name: 'Search' }));
  expect(await screen.findByText(pattern)).toBeTruthy();
  mapClick(12.4, 77.4);
  expect(await screen.findByText(/12\.400000, 77\.400000/)).toBeTruthy();
});

test('failed confirm keeps the modal open, shows the error and retains staged coords', async () => {
  const onConfirm = vi.fn().mockRejectedValue(new Error('Resource not found'));
  const onClose = vi.fn();
  render(<OutletLocationPicker open onClose={onClose} onConfirm={onConfirm} initial={INITIAL} />);
  mapClick(12.6, 77.6);
  fireEvent.click(screen.getByRole('button', { name: 'Confirm location' }));
  expect(await screen.findByText('Resource not found')).toBeTruthy();
  expect(onClose).not.toHaveBeenCalled();
  // staged position still shown — admin can retry or reposition
  expect(screen.getByText(/12\.600000, 77\.600000/)).toBeTruthy();
});
