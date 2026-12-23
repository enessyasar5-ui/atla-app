// Things of the phone that a test can't control: position, notifications, vibration, new windows, random ids.
(() => {
  const did = (window.__did = []);
  // React asks for the time to know when to let the browser breathe. The clock stands still here, so every question costs a little time.
  const { performance } = window;
  let asked = 0;
  const now = performance.now.bind(performance);
  performance.now = () => { asked += 0.02; window.__asked = asked; return now() + asked; };
  // "Do it right after this" is not about time. It runs at once, as in a real browser, and doesn't wait for the clock that stands still.
  const { setTimeout: later, clearTimeout: forget } = window;
  const soon = new Map();
  let nextSoon = -1;
  const channel = new MessageChannel();
  channel.port1.onmessage = ({ data }) => {
    const run = soon.get(data);
    soon.delete(data);
    run?.();
  };
  window.setTimeout = (run, delay, ...args) => {
    if (delay > 0 || typeof run !== 'function') return later(run, delay, ...args);
    const id = nextSoon;
    nextSoon -= 1;
    soon.set(id, () => run(...args));
    channel.port2.postMessage(id);
    return id;
  };
  window.clearTimeout = (id) => (soon.delete(id) ? undefined : forget(id));

  // What the page still waits for. Counted here and not outside, because the outside hears about it a moment too late.
  const waiting = (window.__waiting = { server: 0, map: 0 });
  const until = (target, kind) => {
    waiting[kind] += 1;
    let done = false;
    const end = () => { if (!done) waiting[kind] -= 1; done = true; };
    ['load', 'error', 'loadend'].forEach((name) => target.addEventListener(name, end));
  };
  const { send } = XMLHttpRequest.prototype;
  XMLHttpRequest.prototype.send = function counted(...args) {
    until(this, 'server');
    return send.apply(this, args);
  };
  const { appendChild } = Node.prototype;
  Node.prototype.appendChild = function counted(node) {
    if (node instanceof HTMLScriptElement && node.src.includes('maps.googleapis.com')) until(node, 'map');
    return appendChild.call(this, node);
  };
  const watchers = new Map();
  let nextWatch = 1;
  let last = null;
  const position = ([latitude, longitude, heading = null]) => ({ coords: { latitude, longitude, heading, accuracy: 5 }, timestamp: Date.now() });
  window.__gps = (point) => {
    last = point;
    watchers.forEach((ok) => ok(position(point)));
    return watchers.size;
  };
  const geolocation = {
    watchPosition(ok) {
      const id = nextWatch;
      nextWatch += 1;
      watchers.set(id, ok);
      if (last) ok(position(last));
      return id;
    },
    clearWatch(id) { watchers.delete(id); },
    getCurrentPosition(ok, failed) { if (last) ok(position(last)); else failed?.({ code: 1 }); },
  };
  Object.defineProperty(Navigator.prototype, 'geolocation', { configurable: true, get: () => geolocation });
  Navigator.prototype.vibrate = (pattern) => { did.push({ vibrate: pattern }); return true; };
  window.Notification = class {
    static permission = 'granted';
    static requestPermission() { return Promise.resolve('granted'); }
    constructor(title, options) {
      if (window.__phone?.notifications === 'refused') throw new TypeError('Illegal constructor'); // Chrome on Android
      did.push({ notification: title, ...options });
    }
  };
  window.open = (url) => { did.push({ open: String(url) }); return null; };
  let ids = 0;
  crypto.randomUUID = () => {
    ids += 1;
    return `00000000-0000-4000-8000-${String(ids).padStart(12, '0')}`;
  };
})();
