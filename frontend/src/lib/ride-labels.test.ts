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
    expect(stopDistanceLabel(15)).toBe(stopDistanceLabel(0));
    expect(stopDistanceLabel(16)).toBe('16 m');
  });
});

describe('words from the server', () => {
  it('has a text for every quality and every reason', () => {
    for (const quality of ['EXCELLENT', 'GOOD', 'FAIR', 'FAR', 'WRONG_DIRECTION']) expect(qualityLabel(quality)).not.toBe(quality);
    for (const reason of ['NO_SEATS', 'ROUTE_ORDER_MISMATCH', 'PICKUP_TOO_FAR', 'DESTINATION_TOO_FAR', 'ROUTE_GEOMETRY_MISSING', 'NO_SAFE_STOP_POINT']) {
      expect(rejectionLabel(reason)).not.toBe(reason);
    }
  });
  it('shows an unknown word as it is, so nothing is hidden', () => {
    expect([qualityLabel('NEW'), rejectionLabel('NEW'), rejectionLabel(null)]).toEqual(['NEW', 'NEW', null]);
  });
  it('names a bus stop, and says nothing about an unknown place', () => {
    expect(stopPointLabel('BUS_STOP', 'Bostanlı')).toBe('ESHOT durağı: Bostanlı');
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
