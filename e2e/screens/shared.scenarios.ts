import { at, HOME_CHOSEN, PASSENGER_SERVER, PROFILE, WORK } from './data';
import type { Scenario } from './scenario';

const SEARCH = 'Adres veya yer ara';
const SAVE = 'PATCH /api/me/commute-locations';
const PLACE = { placeId: 'station', name: 'İstasyon', address: 'İstasyon Caddesi 5', latitude: 38.462, longitude: 27.119 };
const server = {
  ...PASSENGER_SERVER,
  'GET /api/places/autocomplete': [{ placeId: 'station', primaryText: 'Karşıyaka İstasyon', secondaryText: 'İzmir' }],
  'GET /api/places/station': PLACE,
  'GET /api/places/reverse': { placeId: 'street', name: '', address: 'Girne Bulvarı 10', latitude: 38.4611, longitude: 27.1222 },
  [SAVE]: { ...PROFILE, homeAddress: PLACE.address, homeLatitude: 38.462, homeLongitude: 27.119, homeSnappedLatitude: 38.4621, homeSnappedLongitude: 27.1191 },
};
const pin = (place: [number, number]) => ({ kind: 'marker', title: 'Ev konumu', position: at(place) });

export const SHARED: Scenario[] = [
  {
    id: '18a', name: 'place picker: search, choose, save',
    answers: server,
    steps: [
      { tap: 'Ev konumunu düzenle' },
      { see: ['Evinin konumunu seç', 'Yalı Mahallesi 1'] },
      { drawn: pin([HOME_CHOSEN[0], HOME_CHOSEN[1]]), times: 1 }, // the place the person chose, not the one moved to a road
      { type: 'k', into: SEARCH },
      { notSent: 'GET /api/places' },
      { type: 'karş', into: SEARCH },
      { sent: `GET /api/places/autocomplete?q=kar%C5%9F&sessionToken=id-1&lat=${HOME_CHOSEN[0]}&lng=${HOME_CHOSEN[1]}`, times: 1 },
      { tap: 'Karşıyaka İstasyon' },
      { sent: 'GET /api/places/station?sessionToken=id-1', times: 1 },
      { see: ['İstasyon Caddesi 5', 'Adres seçildi.'] },
      { notSent: 'GET /api/places/autocomplete' }, // the list would open again and cover the map
      { hidden: 'Karşıyaka İstasyon' },
      { drawn: pin([38.462, 27.119]), times: 1 },
      { mapDid: { do: 'zoom', zoom: 16 } },
      { type: 'karşı', into: SEARCH },
      { sent: 'GET /api/places/autocomplete?q=kar%C5%9F%C4%B1&sessionToken=id-2&lat=38.462&lng=27.119' }, // a new search is a new session
      { tap: 'Kaydet' },
      { sent: SAVE, body: { homeAddress: 'İstasyon Caddesi 5', homePlaceId: 'station', homeLatitude: 38.462, homeLongitude: 27.119 }, times: 1 },
      { hidden: 'Evinin konumunu seç' },
      { see: 'Ev kaydedildi: İstasyon Caddesi 5' },
      { drawn: { kind: 'marker', title: 'Biniş', position: at([38.4621, 27.1191]) }, times: 1 },
      { drawn: { kind: 'marker', title: 'Hedef', position: at(WORK) }, times: 1 },
    ],
  },
  {
    id: '18b', name: 'place picker: move the pin, and saving fails',
    answers: { ...server, [SAVE]: { $status: 500, body: { message: 'kayıt yok' } } },
    steps: [
      { tap: 'Ev konumunu düzenle' },
      { dragMap: { title: 'Ev konumu' }, to: [38.4611, 27.1222] },
      { sent: 'GET /api/places/reverse?lat=38.4611&lng=27.1222', times: 1 },
      { see: ['Girne Bulvarı 10', 'Pin taşındı.'] },
      { answer: { 'GET /api/places/reverse': { $status: 404 } } },
      { tapMap: [38.4633, 27.1244] },
      { see: ['38.46330, 27.12440', 'Konum seçildi.'] },
      { drawn: pin([38.4633, 27.1244]), times: 1 },
      { mapDid: { do: 'pan', at: at([38.4633, 27.1244]) } },
      { tap: 'Kaydet' },
      { sent: SAVE, body: { homeAddress: '38.46330, 27.12440', homeLatitude: 38.4633, homeLongitude: 27.1244 }, times: 1 },
      { see: 'Evinin konumunu seç' },
      { readable: 'Konum kaydedilemedi (500): kayıt yok' },
      { enabled: 'Kaydet' },
    ],
  },
  {
    id: '18c', name: 'place picker: search finds nothing, search is down, map is down',
    maps: 'broken',
    answers: { ...server, 'GET /api/places/autocomplete': [] },
    steps: [
      { tap: 'İş konumunu düzenle' },
      { see: 'Google Maps yüklenemedi; adres aramasıyla seçebilirsin.' },
      { type: 'yok', into: SEARCH },
      { see: 'Sonuç bulunamadı.' },
      { answer: { 'GET /api/places/autocomplete': { $status: 503 } } },
      { type: 'yok yok', into: SEARCH },
      { see: 'Adres araması şu an çalışmıyor; haritadan pin seç.' },
    ],
  },
  {
    id: '18d', name: 'place picker: rests, and asks once for one word',
    answers: server,
    steps: [
      { tap: 'Ev konumunu düzenle' },
      { rests: true },
      { type: 'karş', into: SEARCH },
      { wait: 15_000 },
      { sent: `GET /api/places/autocomplete?q=kar%C5%9F&sessionToken=id-1&lat=${HOME_CHOSEN[0]}&lng=${HOME_CHOSEN[1]}`, times: 0 }, // it was already asked in the step before
      { rests: true },
    ],
  },
  {
    id: '18e', name: 'place picker: the last thing the person did wins over a slow answer',
    answers: { ...server, 'GET /api/places/reverse': { $hold: { placeId: 'old', name: '', address: 'Eski Sokak 1', latitude: 0, longitude: 0 } } },
    steps: [
      { tap: 'Ev konumunu düzenle' },
      { dragMap: { title: 'Ev konumu' }, to: [38.46, 27.12] },
      { answer: { 'GET /api/places/reverse': server['GET /api/places/reverse'] } },
      { dragMap: { title: 'Ev konumu' }, to: [38.46001, 27.12001] }, // about one metre away
      { see: 'Girne Bulvarı 10' },
      { release: true },
      { see: 'Girne Bulvarı 10' },
      { type: 'karş', into: SEARCH },
      { answer: { 'GET /api/places/station': { $hold: PLACE } } },
      { tap: 'Karşıyaka İstasyon' },
      { tapMap: [38.4633, 27.1244] },
      { release: true },
      { hidden: PLACE.address },
      { drawn: pin([38.4633, 27.1244]), times: 1 },
    ],
  },
  {
    id: '18f', name: 'place picker: a place that is still on its way can not be saved',
    answers: { ...server, 'GET /api/places/station': { $hold: PLACE } },
    steps: [
      { tap: 'Ev konumunu düzenle' },
      { enabled: 'Kaydet' },
      { type: 'karş', into: SEARCH },
      { tap: 'Karşıyaka İstasyon' },
      { disabled: 'Kaydet' },
      { release: true },
      { tap: 'Kaydet' },
      { sent: SAVE, body: { homePlaceId: 'station' }, times: 1 },
    ],
  },
  {
    id: '18g', name: 'place picker: the list stays closed after a choice, also when a search is still on its way',
    answers: server,
    steps: [
      { tap: 'Ev konumunu düzenle' },
      { type: 'karş', into: SEARCH },
      { answer: { 'GET /api/places/autocomplete': { $hold: server['GET /api/places/autocomplete'] } } },
      { type: 'Karşıyaka İstasyon', into: SEARCH },
      { tap: 'Karşıyaka İstasyon' },
      { release: true },
      { hidden: 'Karşıyaka İstasyon' },
    ],
  },
];
