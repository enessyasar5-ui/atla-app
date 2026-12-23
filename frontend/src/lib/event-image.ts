/**
 * Etkinliğin fotoğrafı henüz yok: hep aynı kalan rastgele bir resim gösterilir.
 * Adrese yalnız sayı yazılır. Etkinliğin ya da şirketin adı yabancı bir siteye gitmesin.
 */
export function eventImage(eventId: number) {
  return `https://picsum.photos/seed/atla-${eventId}/1200/800`;
}
