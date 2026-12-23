/** Google Haritalar'ın kendisi ve yalnızca bu klasörde kullanılan türleri. */
export type GoogleMaps = typeof google.maps;
export type MapPoint = google.maps.LatLng | google.maps.LatLngLiteral;

import { type LatLng } from '../../lib/geo';

declare global {
  interface Window {
    google?: typeof google;
    __transportGoogleMapsPromise?: Promise<void>;
    __transportGoogleMapsInit?: () => void;
  }
}

export function googlePoint(point: LatLng) {
  return {
    lat: point.latitude,
    lng: point.longitude,
  };
}

export function loadGoogleMapsScript() {
  // googleapi: anahtar koda/repoya yazilmaz, frontend/.env dosyasindaki VITE_GOOGLE_MAPS_API_KEY'den okunur
  const apiKey = import.meta.env.VITE_GOOGLE_MAPS_API_KEY;
  if (!apiKey) {
    return Promise.reject(new Error('VITE_GOOGLE_MAPS_API_KEY is not configured'));
  }

  if (window.google?.maps?.Map) {
    return ensureGoogleMapsGeometryLibrary();
  }

  const currentScript = document.querySelector<HTMLScriptElement>('script[data-transport-google-maps="true"]');
  if (window.__transportGoogleMapsPromise && currentScript?.src.includes('callback=__transportGoogleMapsInit')) {
    return window.__transportGoogleMapsPromise.then(() => ensureGoogleMapsGeometryLibrary());
  }

  currentScript?.remove();

  window.__transportGoogleMapsPromise = new Promise<void>((resolve, reject) => {
    const timeout = window.setTimeout(() => reject(new Error('Google Maps script load timed out')), 8000);
    window.__transportGoogleMapsInit = () => {
      window.clearTimeout(timeout);
      resolve();
    };

    const script = document.createElement('script');
    script.src = `https://maps.googleapis.com/maps/api/js?key=${encodeURIComponent(apiKey)}&language=tr&region=TR&libraries=geometry,routes&loading=async&callback=__transportGoogleMapsInit`;
    script.async = true;
    script.defer = true;
    script.dataset.transportGoogleMaps = 'true';
    script.addEventListener('error', () => {
      window.clearTimeout(timeout);
      reject(new Error('Google Maps script failed to load'));
    }, { once: true });
    document.head.appendChild(script);
  });

  return window.__transportGoogleMapsPromise.then(() => ensureGoogleMapsGeometryLibrary());
}

async function ensureGoogleMapsGeometryLibrary() {
  const googleMaps = window.google?.maps;
  if (!googleMaps) {
    return;
  }

  if (googleMaps.geometry?.encoding && googleMaps.DirectionsService && googleMaps.DirectionsRenderer) {
    return;
  }

  if (typeof googleMaps.importLibrary === 'function') {
    const geometryLibrary = googleMaps.geometry?.encoding
      ? null
      : googleMaps.importLibrary('geometry');
    const routesLibrary = (!googleMaps.DirectionsService || !googleMaps.DirectionsRenderer)
      ? googleMaps.importLibrary('routes')
      : null;

    const [, routes] = await Promise.all([geometryLibrary, routesLibrary]);
    if (routes) {
      const { DirectionsService, DirectionsRenderer } = routes as google.maps.RoutesLibrary;
      Object.assign(googleMaps, {
        DirectionsService: googleMaps.DirectionsService ?? DirectionsService,
        DirectionsRenderer: googleMaps.DirectionsRenderer ?? DirectionsRenderer,
      });
    }
  }
}
