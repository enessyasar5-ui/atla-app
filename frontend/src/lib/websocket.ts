import { Client } from '@stomp/stompjs';
import SockJS from 'sockjs-client';
import { useAppStore } from '../store/app-store';

let stompClient: Client | null = null;
const whenConnected = new Set<() => void>();

/** Her bağlanışta (kopup yeniden bağlanınca da) çalışır. Dönen işlev bunu bitirir. */
export function onEveryConnect(run: () => void): () => void {
  whenConnected.add(run);
  return () => { whenConnected.delete(run); };
}

function getBaseUrl(): string {
  const configured = import.meta.env.VITE_API_BASE_URL as string | undefined;
  if (configured) return configured;
  // Aynı origin → SockJS '/ws' Vite proxy üstünden backend'e gider (tek tünel yeter).
  return window.location.origin;
}

export function getStompClient(): Client {
  if (stompClient) return stompClient;

  const client = new Client({
    webSocketFactory: () => new SockJS(`${getBaseUrl()}/ws`),
    reconnectDelay: 5_000,
    onStompError: (frame) => {
      console.error('STOMP error', frame);
    },
  });
  // connectHeaders bir OBJE olmalı (fonksiyon değil). Fonksiyon verilince @stomp/stompjs
  // onu yok sayar ve CONNECT frame'ine Authorization gitmez → backend bağlantıyı reddeder.
  // beforeConnect ile her (yeniden)bağlanıştan önce taze token ile set ediyoruz.
  client.beforeConnect = () => {
    client.connectHeaders = { Authorization: `Bearer ${useAppStore.getState().token ?? ''}` };
  };
  client.onConnect = () => whenConnected.forEach((run) => run());
  stompClient = client;

  return stompClient;
}

export function disconnectStomp() {
  if (stompClient?.active) {
    void stompClient.deactivate();
  }
  stompClient = null;
}

// Sunucu kim olduğunu yalnız bağlanırken sorar. Hesap değişince eski hattı kapat, yoksa yeni kişi eskisinin hattında kalır.
useAppStore.subscribe((state, before) => {
  if (state.token !== before.token) disconnectStomp();
});
