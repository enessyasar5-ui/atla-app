/**
 * Telefon bildirimi. Android'de sayfa kendisi bildirim açamaz (`new Notification` hata fırlatır), bunu service worker yapar.
 * Bildirim bir ektir: gösterilemezse ekran yine çalışır.
 */
export async function notify(title: string, options: NotificationOptions) {
  try {
    if (!('Notification' in window) || Notification.permission !== 'granted') return;
    const worker = await navigator.serviceWorker?.getRegistration();
    if (worker) await worker.showNotification(title, options);
    else new Notification(title, options);
  } catch { /* bu telefon izin vermiyor */ }
}
