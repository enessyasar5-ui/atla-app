import { DRIVER_PROFILE, PASSENGER_SERVER } from './data';
import type { Scenario } from './scenario';

/** Events, reservations and profile: the pages around the ride. */
const CONCERT = {
  id: 501, title: 'Sahil Konseri', description: 'Açık havada iki saat müzik.', eventDate: '2026-12-26T20:00:00', capacity: 100, prepaidAmount: 0,
  venueId: 9, venueName: 'Alsancak Sahne', context: 'INDIVIDUAL', visibility: 'PUBLIC', paymentMode: 'USER_PAID', type: 'CONCERT', reservedCount: 90, remainingCapacity: 10,
  packages: [{ id: 1, name: 'Ayakta', price: 180, recommended: false }, { id: 2, name: 'Masa', description: 'Ön sıra', price: 360, recommended: true }],
};
const CAFE = { ...CONCERT, id: 502, title: 'Kahve Buluşması', type: 'CAFE', venueName: 'Bostanlı Kafe', capacity: 20, reservedCount: 20, remainingCapacity: 0, packages: [{ id: 3, name: 'Giriş', price: 90, recommended: true }] };
const SEMINAR = { ...CONCERT, id: 503, title: 'Yol Güvenliği', type: 'SEMINAR', paymentMode: 'COMPANY_PAID', reservedCount: 5, remainingCapacity: 95, packages: [] };
const WAITING = {
  id: 71, eventId: 501, status: 'AWAITING_PAYMENT', createdAt: '2026-12-23T08:00:00', userName: 'Deniz Yolcu', eventTitle: 'Sahil Konseri', venueName: 'Alsancak Sahne',
  paymentRequired: true, payUntil: '2026-12-23T08:30:00', amountToPay: 180, packageId: 2, packageName: 'Masa', arrivalByCar: true, freeCancellation: true,
};
const server = {
  ...PASSENGER_SERVER,
  'GET /api/events?context=INDIVIDUAL': [CONCERT, CAFE, SEMINAR],
  'GET /api/events/501': CONCERT,
  'GET /api/events/501/rides': [],
  'GET /api/notices': [],
  'GET /api/referrals/me': { code: 'DENIZ1', invitedCount: 0, rewardPoints: 0 },
  'GET /api/blocks': [],
  'GET /api/ratings/users/1': { userId: 1, average: 4.8, count: 5 },
  'GET /api/safety/emergency-contact': {},
};

export const PAGES: Scenario[] = [
  {
    id: '23', name: 'events: find one by kind and by name', path: '/events', answers: server,
    steps: [
      { see: ['Sahil Konseri', 'Kahve Buluşması', 'Yol Güvenliği', '3 sonuç', 'Son 10 yer', 'Dolu', '95 yer', 'Şirket karşılar', "180 TL / 100 Atla Puan'dan"] },
      { tap: '☕ Kafe' },
      { see: '1 sonuç' },
      { hidden: 'Sahil Konseri' },
      { tap: 'Tümü' },
      { type: 'ALSANCAK', into: 'Etkinlik, mekân veya ilçe ara…' },
      { see: '2 sonuç' },
      { type: 'yok böyle bir şey', into: 'Etkinlik, mekân veya ilçe ara…' },
      { see: 'Bu seçim için uygun etkinlik yok.' },
    ],
  },
  {
    id: '24', name: 'an event: choose a package, come by car, reserve', path: '/events/501',
    answers: { ...server, 'POST /api/reservations/events/501': { $status: 409, body: { code: 'EVENT_FULL', message: 'Etkinlik dolu' } } },
    steps: [
      { see: ['Sahil Konseri', '10 yer kaldı', '90 / 100 kişi kayıtlı', 'Masa', 'Önerilen', '360 TL'] },
      { tap: 'Rezerve et' },
      { sent: 'POST /api/reservations/events/501?packageId=2', times: 1 },
      { see: 'Etkinlik dolu, yer kalmadı.' },
      { enabled: 'Rezerve et' },
      { answer: { 'POST /api/reservations/events/501': WAITING } },
      { tap: 'Arabamla geleceğim' },
      { see: '180 TL' }, // half of 360
      { tap: 'Rezerve et' },
      { sent: 'POST /api/reservations/events/501?packageId=2&byCar=true', times: 1 },
      { see: ['Rezervasyon oluşturuldu · ödeme bekliyor', 'Ödenecek tutar:', 'Yerin saat 08:30 olana kadar ayrıldı.'] },
      { hidden: 'Rezervasyon onaylandı' }, // nothing is paid yet
    ],
  },
  {
    id: '25', name: 'cancel a reservation: money that was not sent is not called sent', path: '/events/501',
    answers: { ...server, 'GET /api/reservations': [{ ...WAITING, status: 'CONFIRMED' }], 'POST /api/reservations/71/cancel': { $status: 500 } },
    steps: [
      { see: ['Bu etkinlikte rezervasyonun var', 'Şimdi iptal edersen ücretin tamamı iade edilir.'] },
      { tap: 'Rezervasyonu iptal et' },
      { notSent: 'POST /api/reservations' }, // it asks once more
      { tap: 'Evet, iptal et' },
      { see: 'İptal edilemedi. Tekrar dene.' },
      { answer: { 'POST /api/reservations/71/cancel': { ...WAITING, status: 'CANCELLED', refundedAmount: 0, pendingRefundAmount: 180 }, 'GET /api/reservations': [] } },
      { tap: 'Evet, iptal et' },
      { sent: 'POST /api/reservations/71/cancel', times: 1 },
      { see: 'Rezervasyon iptal edildi. 180 TL iaden bekliyor, henüz gönderilmedi.' },
      { hidden: 'iade edilecek' },
    ],
  },
  {
    id: '26', name: 'go to an event with a driver', path: '/events/501',
    answers: {
      ...server,
      'GET /api/events/501/rides': [{ routeOfferId: 7, driverFirstName: 'Ada', departureTime: '2026-12-26T19:00:00', remainingSeats: 2, originName: 'Karşıyaka çevresi', active: true, destinationLatitude: 38.43, destinationLongitude: 27.14 }],
    },
    steps: [
      { see: ['Bu etkinliğe giden sürücüler', 'Ada', 'Karşıyaka çevresi · 19:00 · 2 boş koltuk'] },
      { tap: 'Bu sürücüyle git' },
      { sent: 'POST /api/routes/matches', body: { destinationLatitude: 38.43, destinationLongitude: 27.14 }, times: 1 },
      { see: 'Aktif sürücüler · 2' },
    ],
  },
  {
    id: '27', name: 'profile: news, and company mode needs a company', path: '/profile',
    answers: {
      ...server, 'GET /api/reservations': [WAITING, { ...WAITING, id: 72, status: 'CANCELLED' }],
      'GET /api/notices': [{ id: 5, kind: 'DRIVER_APPROVED', title: 'Sürücü başvurun onaylandı', body: 'Artık rota ilan edebilirsin.', createdAt: '2026-12-23T07:00:00', read: false }],
      'POST /api/notices/read': {}, 'PATCH /api/me/context': { $status: 403, body: { code: 'COMPANY_MEMBERSHIP_REQUIRED' } },
      'POST /api/company/join': { $status: 404, body: { code: 'INVITE_INVALID' } },
    },
    steps: [
      { see: ['Deniz Yolcu', 'Yolcu', '4.8 (5)', 'Sürücü başvurun onaylandı'] },
      { answer: { 'GET /api/notices': [] } },
      { tap: 'Okudum' },
      { sent: 'POST /api/notices/read', times: 1 },
      { hidden: 'Sürücü başvurun onaylandı' },
      { tap: 'Şirket' },
      { sent: 'PATCH /api/me/context', body: { activeContext: 'COMPANY' }, times: 1 },
      { see: 'Şirket modu için şirket üyeliği gerekli.' },
      { check: 'Şirket davet kodu' },
    ],
  },
  {
    id: '28', name: 'profile: language, and deleting the account in two steps', path: '/profile',
    answers: {
      ...server, 'GET /api/me': DRIVER_PROFILE, 'GET /api/ratings/users/2': { userId: 2, average: null, count: 0 },
      'POST /api/privacy/deletion': {}, 'DELETE /api/privacy/deletion': {},
    },
    steps: [
      { see: ['Ada Sürücü', 'Sürücü', '340 P', 'Yeni'] },
      { tap: 'Hesabımı sil' },
      { notSent: 'POST /api/privacy' },
      { see: 'Hesabın 30 gün sonra kalıcı olarak silinir' },
      { answer: { 'GET /api/privacy': { legalVersion: '1', termsAcceptedVersion: '1', deletionRequestedAt: '2026-12-23T08:00:00', deletionScheduledFor: '2027-01-22T08:00:00' } } },
      { tap: 'Evet, hesabımı sil' },
      { sent: 'POST /api/privacy/deletion', times: 1 },
      { see: 'Hesabın 22.01.2027 tarihinde silinecek.' },
      { answer: { 'GET /api/privacy': { legalVersion: '1', termsAcceptedVersion: '1' } } },
      { tap: 'Silme isteğini geri al' },
      { sent: 'DELETE /api/privacy/deletion', times: 1 },
      { see: 'Hesabımı sil' },
      { tap: 'EN' },
      { see: 'Log out' },
      { hidden: 'Çıkış yap' },
    ],
  },
];
