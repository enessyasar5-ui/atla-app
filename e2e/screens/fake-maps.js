// A stand-in for Google Maps. It draws nothing and writes down everything the app asks it to draw.
// window.__map.live = what is on the map now, window.__map.log = every call since the last look.
(() => {
  const settings = Object.assign({ zoom: 12, directions: false }, window.__mapsSettings);
  const map = (window.__map = { live: [], log: [], maps: [], fire: null });
  const num = (value) => (typeof value === 'function' ? value() : value);
  const at = (p) => (p ? `${num(p.lat).toFixed(5)},${num(p.lng).toFixed(5)}` : null);
  const latLng = (lat, lng) => ({ lat: () => lat, lng: () => lng });
  const plain = (value) => {
    if (value == null || typeof value !== 'object') return typeof value === 'function' ? 'fn' : value;
    if (Array.isArray(value)) return value.map(plain);
    if ('lat' in value && 'lng' in value) return at(value);
    return Object.fromEntries(Object.entries(value).filter(([key]) => key !== 'map').map(([key, item]) => [key, plain(item)]));
  };

  class Overlay {
    constructor(kind, options = {}) {
      this.listeners = {};
      this.drawn = { kind, ...plain(options) };
      map.log.push({ do: 'draw', ...this.drawn });
      this.map = options.map;
      if (options.map) map.live.push(this);
    }
    setMap(target) {
      map.live = map.live.filter((item) => item !== this);
      this.map = target;
      if (target) map.live.push(this);
      else map.log.push({ do: 'remove', kind: this.drawn.kind, title: this.drawn.title });
    }
    setPosition(p) { this.drawn.position = at(p); map.log.push({ do: 'move', title: this.drawn.title, to: at(p) }); }
    setPath(path) { this.drawn.path = plain(path); map.log.push({ do: 'path', path: this.drawn.path }); }
    addListener(name, handler) {
      this.listeners[name] = handler;
      return { remove: () => { delete this.listeners[name]; } };
    }
  }

  class LatLngBounds {
    constructor() { this.points = []; }
    extend(p) { this.points.push([num(p.lat), num(p.lng)]); return this; }
    isEmpty() { return this.points.length === 0; }
    box() {
      const lats = this.points.map((p) => p[0]);
      const lngs = this.points.map((p) => p[1]);
      return [Math.min(...lats), Math.min(...lngs), Math.max(...lats), Math.max(...lngs)].map((n) => n.toFixed(5)).join(' ');
    }
  }

  class GoogleMap {
    constructor(element, options) {
      this.listeners = {};
      this.zoom = settings.zoom;
      this.element = element;
      // a map that left the screen takes its drawings with it
      map.live = map.live.filter((item) => item.map.element.isConnected);
      map.maps.push(this);
      map.log.push({ do: 'map', ...plain(options) });
    }
    fitBounds(bounds, padding) { map.log.push({ do: 'fit', box: bounds.box(), padding: plain(padding) }); }
    setCenter(p) { map.log.push({ do: 'center', at: at(p) }); }
    panTo(p) { map.log.push({ do: 'pan', at: at(p) }); }
    setZoom(zoom) { this.zoom = zoom; map.log.push({ do: 'zoom', zoom }); }
    getZoom() { return this.zoom; }
    addListener(name, handler) {
      this.listeners[name] = handler;
      return { remove: () => { delete this.listeners[name]; } };
    }
  }

  class InfoWindow extends Overlay {
    constructor(options) { super('bubble', { ...options, content: String(options.content).replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim() }); }
    open(options) { this.map = options.map; if (!map.live.includes(this)) map.live.push(this); }
    close() { this.setMap(null); }
  }

  class DirectionsService {
    route(request, done) {
      map.log.push({ do: 'directions', ...plain(request) });
      if (!settings.directions) return;
      const middle = latLng((num(request.origin.lat) + num(request.destination.lat)) / 2 + 0.001, (num(request.origin.lng) + num(request.destination.lng)) / 2);
      const ends = [request.origin, request.destination].map((p) => latLng(num(p.lat), num(p.lng)));
      done({ routes: [{ overview_path: [ends[0], middle, ends[1]] }] }, 'OK');
    }
  }

  function decodePath(encoded) {
    const points = [];
    const sum = [0, 0];
    let index = 0;
    while (index < encoded.length) {
      for (const axis of [0, 1]) {
        let result = 0;
        let shift = 0;
        let byte;
        do {
          byte = encoded.charCodeAt(index) - 63;
          index += 1;
          result |= (byte & 0x1f) << shift;
          shift += 5;
        } while (byte >= 0x20);
        sum[axis] += result & 1 ? ~(result >> 1) : result >> 1;
      }
      points.push(latLng(sum[0] / 1e5, sum[1] / 1e5));
    }
    return points;
  }

  const fits = (item, wanted) => Object.entries(wanted).every(([key, value]) => JSON.stringify(item.drawn[key]) === JSON.stringify(value));
  /** A finger on the map: on a drawn thing (wanted), or on an empty place (no wanted, only a point). */
  map.fire = (event, wanted, point) => {
    const places = wanted ? map.live.filter((item) => fits(item, wanted)) : map.maps;
    const target = places.find((item) => item.listeners[event] && (item.element ?? item.map.element).isConnected);
    if (!target) return false;
    if (event === 'dragend') target.drawn.position = point.map((n) => n.toFixed(5)).join(','); // Google moves the pin itself
    target.listeners[event]({ latLng: point ? latLng(point[0], point[1]) : null });
    return true;
  };

  class Pair { constructor(a, b) { this.a = a; this.b = b; } }
  window.google = {
    maps: {
      Map: GoogleMap,
      LatLngBounds,
      InfoWindow,
      Marker: class extends Overlay { constructor(options) { super('marker', options); } },
      Polyline: class extends Overlay { constructor(options) { super('line', options); } },
      Size: Pair,
      Point: Pair,
      SymbolPath: { CIRCLE: 0 },
      TravelMode: { DRIVING: 'DRIVING', WALKING: 'WALKING' },
      DirectionsStatus: { OK: 'OK' },
      DirectionsService,
      DirectionsRenderer: class {},
      geometry: { encoding: { decodePath } },
    },
  };
  window.__transportGoogleMapsInit?.();
})();
