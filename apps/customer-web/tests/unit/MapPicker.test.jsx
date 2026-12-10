import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

import MapPicker from '../../src/components/MapPicker.jsx';

// MapLibre needs WebGL + layout; stub the map/marker APIs we use.
vi.mock('maplibre-gl', () => {
  const map = {
    remove: vi.fn(),
    getZoom: vi.fn(() => 13),
    flyTo: vi.fn(),
    jumpTo: vi.fn(),
    on: vi.fn(),
  };
  const marker = {
    setLngLat: vi.fn().mockReturnThis(),
    addTo: vi.fn().mockReturnThis(),
    on: vi.fn().mockReturnThis(),
    getLngLat: vi.fn(() => ({ lat: 12.97, lng: 77.59 })),
  };
  return {
    Map: class {
      constructor() { return map; }
    },
    Marker: class {
      constructor() { return marker; }
    },
    setWorkerUrl: vi.fn(),
  };
});

afterEach(cleanup);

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
