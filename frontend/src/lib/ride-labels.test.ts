import { afterEach, describe, expect, it } from 'vitest';
import { useAppStore } from '../store/app-store';
import { cssColorFor, metersLabel, minutesLabel, qualityLabel, rejectionLabel, stopDistanceLabel, stopPointLabel } from './ride-labels';

afterEach(() => useAppStore.setState({ language: 'TR' }));

describe('numbers', () => {
  it('metres, and kilometres from 1000', () => {
    expect([0, 149.6, 999, 1000, 1240].map((value) => metersLabel(value))).toEqual(['0 m', '150 m', '999 m', '1.0 km', '1.2 km']);
  });
  it('minutes, never zero', () => {
    expect([10, 90, 1800].map((value) => minutesLabel(value))).toEqual(['1 dk', '2 dk', '30 dk']);
  });
  it('up to 15 metres is on the road', () => {
    expect([0, 15].map((value) => stopDistanceLabel(value))).toEqual(['rota üzeri', 'rota üzeri']);
    expect([metersLabel(null), stopDistanceLabel(undefined), minutesLabel(null)]).toEqual(['Ölçülmedi', 'Ölçülmedi', 'Süre yok']);
    expect(stopDistanceLabel(16)).toBe('16 m');
  });
});

describe('words from the server', () => {
  it('has the right text for every quality', () => {
    const texts = { EXCELLENT: 'Çok uygun', GOOD: 'Uygun', FAIR: 'Yürünebilir', FAR: 'Uzak', WRONG_DIRECTION: 'Ters yön' };
    for (const [quality, text] of Object.entries(texts)) expect(qualityLabel(quality)).toBe(text);
    expect(qualityLabel(null)).toBe('Bekliyor');
  });
  it('has the right text for every reason', () => {
    const texts = {
      NO_SEATS: 'Uygun yer yok',
      ROUTE_ORDER_MISMATCH: 'Bu rota hedef yönüne gitmiyor',
      PICKUP_TOO_FAR: 'Biniş noktası rotaya uzak',
      DESTINATION_TOO_FAR: 'Hedef rota bitişine uzak',
      ROUTE_GEOMETRY_MISSING: 'Rota geometrisi hazır değil',
      NO_SAFE_STOP_POINT: 'Yakında aracın güvenle durabileceği nokta yok',
    };
    for (const [reason, text] of Object.entries(texts)) expect(rejectionLabel(reason)).toBe(text);
  });
  it('shows an unknown word as it is, so nothing is hidden', () => {
    expect([qualityLabel('NEW'), rejectionLabel('NEW'), rejectionLabel(null)]).toEqual(['NEW', 'NEW', null]);
  });
  it('names a bus stop, and says nothing about an unknown place', () => {
    expect(stopPointLabel('BUS_STOP', 'Bostanlı')).toBe('ESHOT durağı: Bostanlı');
    expect(stopPointLabel('BUS_STOP')).toBe('ESHOT durağı');
    expect(stopPointLabel('MAIN_STREET')).toBe('Ana cadde üzeri');
    expect(stopPointLabel('SIDE_STREET')).toBe('Ara sokak');
    expect(stopPointLabel('OTHER')).toBeNull();
  });
  it('follows the language of the app', () => {
    useAppStore.setState({ language: 'EN' });
    expect(minutesLabel(600)).toBe('10 min');
  });
});

it('a colour we do not know is grey', () => {
  expect(cssColorFor(' Kırmızı ')).toBe('#DC2626');
  expect(cssColorFor('mor')).toBe('#AFA79C');
  expect(cssColorFor(null)).toBe('#AFA79C');
});
