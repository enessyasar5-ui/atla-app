import { getStompClient, onEveryConnect } from '../../lib/websocket';

/** Bağlantı kurulunca konuyu dinler, koparsa yeniden bağlanınca yine dinler. Dönen işlev dinlemeyi bitirir. */
export function listen<T>(topic: string, onMessage: (body: T) => void): () => void {
  const client = getStompClient();
  let subscription: { unsubscribe: () => void } | undefined;
  let ended = false;

  // Bağlantı hazır değilken subscribe hata fırlatır; yakalanmazsa bütün ekranı çökertir. Bağlanınca yeniden denenir.
  const subscribe = () => {
    if (ended) return;
    try {
      subscription = client.subscribe(topic, (frame) => {
        try {
          onMessage(JSON.parse(frame.body) as T);
        } catch { /* okunamayan mesaj yoksayılır */ }
      });
    } catch { /* bağlantı henüz yok */ }
  };

  const forget = onEveryConnect(subscribe);
  if (client.connected) subscribe();
  else if (!client.active) client.activate();

  return () => {
    ended = true;
    forget();
    try { subscription?.unsubscribe(); } catch { /* bağlantı zaten yok */ }
  };
}
