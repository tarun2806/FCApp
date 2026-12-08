/**
 * Permission-aware wrapper around navigator.geolocation.
 *
 * Resolves to a discriminated result instead of throwing:
 *   { status: 'ok', latitude, longitude, accuracy }
 *   { status: 'denied' | 'unavailable' | 'timeout' | 'unsupported' | 'error', message }
 *
 * When the Permissions API is available we pre-check the geolocation
 * permission so a previously-denied grant never re-prompts the user.
 */
export async function requestCurrentPosition({ timeout = 10000 } = {}) {
  if (typeof navigator === 'undefined' || !navigator.geolocation) {
    return { status: 'unsupported', message: 'Location is not supported by this browser.' };
  }

  try {
    // Permissions API is Chromium-only today; absence is not an error.
    const status = await navigator.permissions?.query({ name: 'geolocation' });
    if (status && status.state === 'denied') {
      return {
        status: 'denied',
        message: 'Location permission is blocked. Enable it in your browser settings, or choose a saved/search location instead.',
      };
    }
  } catch { /* permissions.query unsupported — proceed to request */ }

  return new Promise((resolve) => {
    navigator.geolocation.getCurrentPosition(
      (pos) => resolve({
        status: 'ok',
        latitude: pos.coords.latitude,
        longitude: pos.coords.longitude,
        accuracy: pos.coords.accuracy,
      }),
      (err) => {
        if (err.code === 1) {
          resolve({ status: 'denied', message: 'Location access was declined. You can still search or pick a saved address.' });
        } else if (err.code === 2) {
          resolve({ status: 'unavailable', message: 'Your location could not be determined. Check that location services are on, or enter an address.' });
        } else if (err.code === 3) {
          resolve({ status: 'timeout', message: 'Location request timed out. Try again or enter an address manually.' });
        } else {
          resolve({ status: 'error', message: 'Could not get your location. Enter an address instead.' });
        }
      },
      { timeout, enableHighAccuracy: false, maximumAge: 60000 },
    );
  });
}
