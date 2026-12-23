import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import type { Page, WebSocketRoute } from '@playwright/test';

/** One screen with everything around it faked: server, map, live connection, position and clock. Nothing leaves this computer. */

/** `$hold` keeps the answer back until the step `release`. */
export type Answer = unknown | { $status: number; body?: unknown } | { $hold: unknown } | '$offline';
export type Answers = Record<string, Answer>;
export type Point = [latitude: number, longitude: number, heading?: number];
export type Request = { call: string; body?: unknown };
export type Frame = { do: 'connect' | 'subscribe' | 'unsubscribe' | 'publish'; to: string; body?: unknown };
export type Drawn = Record<string, unknown>;
export type Look = {
  requests: Request[];
  frames: Frame[];
  did: Record<string, unknown>[];
  mapLog: Drawn[];
  map: Drawn[];
  html: string;
  saved: string | null;
  url: string;
};

export type StageOptions = {
  answers: Answers;
  store?: Record<string, unknown>;
  savedStop?: unknown;
  maps?: 'ok' | 'broken';
  mapsSettings?: { zoom?: number; directions?: boolean };
  /** `refused`: like Chrome on Android, where a page can't make a notification itself */
  phone?: { notifications?: 'refused' };
};

const START = new Date('2026-12-23T08:00:00+03:00');
const pause = (milliseconds: number) => new Promise((resolve) => { setTimeout(resolve, milliseconds); });
const file = (name: string) => readFileSync(fileURLToPath(new URL(name, import.meta.url)), 'utf8');

export class Stage {
  readonly unanswered: string[] = [];
  readonly crashes: string[] = [];
  private readonly answers: Answers;
  private requests: Request[] = [];
  private frames: Frame[] = [];
  private readonly ids: string[] = [];
  private held: (() => Promise<void>)[] = [];
  private socket: WebSocketRoute | null = null;
  private topics = new Map<string, string>();
  private messages = 0;

  constructor(readonly page: Page, private readonly options: StageOptions) {
    this.answers = { ...options.answers };
  }

  async set() {
    const { page, options } = this;
    await page.clock.install({ time: START });
    await page.clock.pauseAt(new Date(START.getTime() + 1000));
    await page.addInitScript(({ store, savedStop, mapsSettings, phone }) => {
      Object.assign(window, { __mapsSettings: mapsSettings, __phone: phone });
      if (sessionStorage.getItem('stage')) return; // a reload keeps what the app saved
      sessionStorage.setItem('stage', 'set');
      localStorage.setItem('social-mobile-store', JSON.stringify({ state: store, version: 0 }));
      if (savedStop) localStorage.setItem('savedVirtualStop', JSON.stringify(savedStop));
    }, {
      store: { mode: 'individual', token: 'test-only', theme: 'light', language: 'TR', notificationsEnabled: true, ...options.store },
      savedStop: options.savedStop,
      mapsSettings: options.mapsSettings ?? {},
      phone: options.phone ?? {},
    });
    await page.addInitScript(file('./fake-browser.js'));
    page.on('pageerror', (error) => this.crashes.push(error.message));

    await page.route((url) => url.hostname !== '127.0.0.1', async (route) => {
      if (!route.request().url().includes('maps.googleapis.com/maps/api/js')) return route.abort();
      // The map always comes after the answers of the server. Without this the two race, and the result changes from day to day.
      while ((await this.waiting()).server > 0) await pause(5);
      return options.maps === 'broken' ? route.abort() : route.fulfill({ contentType: 'text/javascript', body: file('./fake-maps.js') });
    });
    await page.route((url) => url.pathname.startsWith('/api/'), async (route) => {
      const request = route.request();
      const url = new URL(request.url());
      const call = `${request.method()} ${url.pathname}${url.search}`.replace(/00000000-0000-4000-8000-\d{12}/, (id) => this.nameOf(id));
      const text = request.postData();
      this.requests.push(text ? { call, body: JSON.parse(text) } : { call });
      const key = [call, `${request.method()} ${url.pathname}`].find((name) => name in this.answers);
      if (!key) this.unanswered.push(call);
      const answer = (key ? this.answers[key] : { $status: 404, body: { code: 'NO_ANSWER' } }) as { $status?: number; body?: unknown } | '$offline';
      if (answer && typeof answer === 'object' && '$hold' in answer) {
        this.held.push(() => route.fulfill({ json: answer.$hold }));
        return undefined;
      }
      if (answer === '$offline') return route.abort('internetdisconnected');
      if (answer && typeof answer === 'object' && '$status' in answer) return route.fulfill({ status: answer.$status, json: answer.body ?? {} });
      return route.fulfill({ json: answer ?? null });
    });
    await page.route((url) => url.pathname === '/ws/info', (route) => route.fulfill({
      json: { entropy: 1, origins: ['*:*'], cookie_needed: false, websocket: true },
    }));
    await page.routeWebSocket((url) => url.pathname.startsWith('/ws/'), (socket) => this.connect(socket));
  }

  /** The app enters through another page and the menu, like a person does. The profile is known by then. */
  async enter(path = '/transport') {
    if (path !== '/transport') {
      await this.page.goto(path);
      await this.settle();
      return;
    }
    await this.page.goto('/events');
    await this.settle();
    await this.page.locator('nav a[href="/transport"]').click();
    await this.settle();
  }

  answer(changes: Answers) {
    Object.assign(this.answers, changes);
  }

  /** Random ids get a name in the order the server sees them: id-1, id-2. */
  private nameOf(id: string) {
    if (!this.ids.includes(id)) this.ids.push(id);
    return `id-${this.ids.indexOf(id) + 1}`;
  }

  private waiting() {
    return this.page.evaluate(() => (window as unknown as { __waiting: { server: number; map: number } }).__waiting);
  }

  private async idle() {
    for (let i = 0; i < 400; i += 1) {
      await pause(8);
      const { server, map } = await this.waiting();
      if (server === this.held.length && map === 0) return;
    }
    throw new Error('The app never became quiet');
  }

  /** The clock of the page stands still. It moves only here, so the same steps always give the same result. */
  async settle(milliseconds = 400) {
    await this.idle();
    for (let gone = 0; gone < milliseconds; gone += 50) {
      await this.page.clock.runFor(50);
      await this.idle();
    }
  }

  private connect(socket: WebSocketRoute) {
    this.socket = socket;
    this.topics.clear();
    const send = (frame: string) => socket.send(`a${JSON.stringify([frame])}`);
    socket.send('o');
    socket.onMessage((message) => {
      for (const frame of JSON.parse(String(message)) as string[]) {
        const [head, ...rest] = frame.replace(/\0$/, '').split('\n\n');
        const [command, ...lines] = head.trim().split('\n');
        const header = Object.fromEntries(lines.map((line) => [line.slice(0, line.indexOf(':')), line.slice(line.indexOf(':') + 1)]));
        const body = rest.join('\n\n');
        if (command === 'CONNECT' || command === 'STOMP') {
          this.frames.push({ do: 'connect', to: header.Authorization });
          send('CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0');
        }
        if (command === 'SUBSCRIBE') {
          this.topics.set(header.id, header.destination);
          this.frames.push({ do: 'subscribe', to: header.destination });
        }
        if (command === 'UNSUBSCRIBE') {
          this.frames.push({ do: 'unsubscribe', to: this.topics.get(header.id) ?? header.id });
          this.topics.delete(header.id);
        }
        if (command === 'SEND') this.frames.push({ do: 'publish', to: header.destination, body: JSON.parse(body) });
      }
    });
  }

  /** The live connection breaks, like in a tunnel. */
  async drop() {
    await this.socket?.close();
    this.socket = null;
  }

  /** The slow answers come at last. */
  async release() {
    const { held } = this;
    this.held = [];
    for (const answer of held) await answer();
  }

  /** How often React asked for the time while nobody did anything. A screen at rest doesn't ask. */
  async work() {
    const asked = () => this.page.evaluate(() => (window as unknown as { __asked?: number }).__asked ?? 0);
    const before = await asked();
    await pause(300);
    return Math.round((await asked() - before) / 0.02);
  }

  /** The server says something on a live channel. */
  push(topic: string, body: unknown) {
    const id = [...this.topics].find(([, name]) => name === topic)?.[0];
    if (!id || !this.socket) throw new Error(`Nobody listens to ${topic}`);
    this.messages += 1;
    this.socket.send(`a${JSON.stringify([`MESSAGE\nsubscription:${id}\nmessage-id:${this.messages}\ndestination:${topic}\n\n${JSON.stringify(body)}\0`])}`);
  }

  /** Everything that happened since the last look, and what is on the screen now. */
  async look(): Promise<Look> {
    const seen = await this.page.evaluate(() => {
      const w = window as unknown as { __map?: { live: { drawn: Record<string, unknown>; map: { element: Element } }[]; log: Record<string, unknown>[] }; __did: Record<string, unknown>[] };
      return {
        did: w.__did.splice(0),
        mapLog: w.__map?.log.splice(0) ?? [],
        map: w.__map?.live.filter((item) => item.map.element.isConnected).map((item) => item.drawn) ?? [],
        html: document.getElementById('root')?.innerHTML ?? '',
        saved: localStorage.getItem('savedVirtualStop'),
        url: location.pathname + location.search,
      };
    });
    const { requests, frames } = this;
    this.requests = [];
    this.frames = [];
    return { requests, frames, ...seen };
  }
}
