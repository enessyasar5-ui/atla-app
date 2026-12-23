import { describe, expect, it } from 'vitest';
import type { ProfileResponse } from '../../types/api';
import { commutePayload, commutePickerLocation, passengerCommuteLocation } from '.';

const profile = {
  homeAddress: 'Ev sokağı', homePlaceId: 'h', homeLatitude: 38.47, homeLongitude: 27.11, homeSnappedLatitude: 38.4702, homeSnappedLongitude: 27.1103,
  workLatitude: 38.45, workLongitude: 27.2,
} as ProfileResponse;

describe('the two places of a person', () => {
  it('a ride starts at the place on the road, the picker shows the place the person chose', () => {
    expect(passengerCommuteLocation(profile, 'home')).toEqual({ latitude: 38.4702, longitude: 27.1103, address: 'Ev sokağı', placeId: 'h' });
    expect(commutePickerLocation(profile, 'home')).toEqual({ latitude: 38.47, longitude: 27.11, address: 'Ev sokağı', placeId: 'h' });
  });
  it('uses the chosen place when there is none on the road', () => {
    expect(passengerCommuteLocation(profile, 'work')).toMatchObject({ latitude: 38.45, longitude: 27.2 });
  });
  it('a place that is not saved is null, also when the server sends null', () => {
    const empty = { homeLatitude: null, homeLongitude: null } as unknown as ProfileResponse;
    expect([passengerCommuteLocation(empty, 'home'), commutePickerLocation(empty, 'home'), passengerCommuteLocation(null, 'home')]).toEqual([null, null, null]);
  });
  it('saving one place never sends the other', () => {
    const place = { latitude: 1, longitude: 2, address: 'x', placeId: 'p' };
    expect(commutePayload('work', place)).toEqual({ workAddress: 'x', workPlaceId: 'p', workLatitude: 1, workLongitude: 2 });
    expect(Object.keys(commutePayload('home', place)).every((key) => key.startsWith('home'))).toBe(true);
  });
});
