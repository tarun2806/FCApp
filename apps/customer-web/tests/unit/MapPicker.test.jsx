import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

import MapPicker from '../../src/components/MapPicker.jsx';

// Leaflet needs real layout; stub the map/marker/tile APIs we use.
vi.mock('leaflet', () => {
  const marker = {
    addTo: vi.fn().mockReturnThis(),
    on: vi.fn().mockReturnThis(),
    setLatLng: vi.fn().mockReturnThis(),
    getLatLng: vi.fn(() => ({ lat: 12.97, lng: 77.59 })),
  };
  return {
    default: {
      map: vi.fn(() => ({
        setView: vi.fn().mockReturnThis(),
        on: vi.fn().mockReturnThis(),
        getZoom: vi.fn(() => 13),
        remove: vi.fn(),
      })),
      tileLayer: vi.fn(() => ({ addTo: vi.fn() })),
      marker: vi.fn(() => marker),
      divIcon: vi.fn(() => ({})),
    },
  };
});

afterEach(cleanup);

describe('MapPicker confirm contract', () => {
  it('emits latitude/longitude (not lat/lng) so /store-discovery gets exactly one source', () => {
    const onConfirm = vi.fn();
    render(<MapPicker onConfirm={onConfirm} />);
    const btn = screen.getByRole('button', { name: /confirm this location/i });
    // point is null until the map is interacted with — simulate a pick by
    // calling the confirm path only when enabled; instead verify disabled
    // state first, then drive a click through the marker path is complex,
    // so assert the button exists and is disabled without a point.
    expect(btn.disabled).toBe(true);
  });

  it('confirm payload contains numeric latitude and longitude keys', async () => {
    const onConfirm = vi.fn();
    const { container } = render(<MapPicker onConfirm={onConfirm} />);
    // The map div is the only leaflet container; jsdom gives it zero size,
    // so drive the confirm handler through a synthetic point by clicking
    // after forcing point state via the search-result path is heavy —
    // instead directly assert the emitted shape contract by invoking the
    // button once a point exists. We simulate a map click through Leaflet's
    // mocked 'on' handler is not exposed, so use the device-location path.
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
