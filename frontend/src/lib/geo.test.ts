import { describe, expect, it } from 'vitest';
import {
  clamp, coordinateText, cropRouteBetween, decodePolyline, dedupeRouteWaypoints, distanceBetweenMeters,
  isSameCoordinate, isSamePoint, offsetDisplayPoint, pathWithRequiredWaypoints,
} from './geo';

const p = (latitude: number, longitude: number) => ({ latitude, longitude });
// One degree of latitude is 111,320 m here, so 0.001 is 111.32 m.
const road = [p(38.4, 27.1), p(38.41, 27.1), p(38.42, 27.1), p(38.43, 27.1)];

describe('decodePolyline', () => {
  it("reads the example from Google's own page", () => {
    expect(decodePolyline('_p~iF~ps|U_ulLnnqC_mqNvxq`@')).toEqual([p(38.5, -120.2), p(40.7, -120.95), p(43.252, -126.453)]);
  });
  it('gives nothing for an empty text and does not hang on a broken one', () => {
    expect(decodePolyline('')).toEqual([]);
    expect(decodePolyline('_p~')).toHaveLength(1);
  });
});

describe('cropRouteBetween: a passenger sees only their own part of the road', () => {
  it('drops the way before the pickup and after the dropoff', () => {
    const from = p(38.4101, 27.1001);
    const to = p(38.4199, 27.1001);
    expect(cropRouteBetween(road, from, to)).toEqual([from, road[1], road[2], to]);
  });
  it('works on a road to the east too', () => {
    const east = [p(38.4, 27.1), p(38.4, 27.11), p(38.4, 27.12), p(38.4, 27.13)];
    const from = p(38.4001, 27.1101);
    const to = p(38.4001, 27.1199);
    expect(cropRouteBetween(east, from, to)).toEqual([from, east[1], east[2], to]);
  });
  it('still shows only the middle when the two are the wrong way round', () => {
    expect(cropRouteBetween(road, road[2], road[1]).slice(1, -1)).toEqual([road[1], road[2]]);
  });
  it('is a straight line when there is no road', () => {
    expect(cropRouteBetween([road[0]], road[1], road[2])).toEqual([road[1], road[2]]);
  });
});

describe('distances', () => {
  it('measures along a meridian', () => {
    expect(distanceBetweenMeters(p(38.4, 27.1), p(38.401, 27.1))).toBeCloseTo(111.32, 1);
  });
  it('is shorter to the east, because the earth is round', () => {
    expect(distanceBetweenMeters(p(60, 27.1), p(60, 27.101))).toBeCloseTo(55.66, 1);
  });
  it('isSamePoint is exact', () => {
    expect([isSamePoint(p(1, 2), p(1, 2)), isSamePoint(p(1, 2), p(1, 3)), isSamePoint(p(1, 2), p(3, 2))]).toEqual([true, false, false]);
  });
  it('calls two places the same up to about 30 metres', () => {
    expect(isSameCoordinate(p(38.4, 27.1), p(38.40029, 27.1))).toBe(true);
    expect(isSameCoordinate(p(38.4, 27.1), p(38.40031, 27.1))).toBe(false);
    expect(isSameCoordinate(p(38.4, 27.1), p(38.4, 27.10031))).toBe(false);
  });
});

describe('pathWithRequiredWaypoints: the line must pass the stops', () => {
  const [from, to] = [road[0], road[3]];
  it('keeps the road when the stops are near it', () => {
    expect(pathWithRequiredWaypoints(road, from, [], to)).toBe(road);
    expect(pathWithRequiredWaypoints(road, from, [p(38.41, 27.102)], to)).toBe(road); // about 174 m
  });
  it('goes through a stop that is more than 250 metres away', () => {
    const far = p(38.41, 27.11);
    expect(pathWithRequiredWaypoints(road, from, [far], to)).toEqual([from, far, to]);
  });
  it('knows a road with a corner', () => {
    const corner = [p(38.4, 27.1), p(38.4, 27.2), p(38.5, 27.2)];
    const via = (stop: { latitude: number; longitude: number }) => pathWithRequiredWaypoints(corner, corner[0], [stop], corner[2]);
    expect(via(p(38.4018, 27.15))).toBe(corner); // 200 m north of the first piece
    expect(via(p(38.45, 27.2023))).toBe(corner); // 200 m east of the second piece
    expect(via(p(38.4027, 27.15))).toHaveLength(3); // 300 m
    expect(via(p(38.4027, 27.15))).not.toBe(corner);
    expect(via(p(38.45, 27.2035))).not.toBe(corner); // 305 m
  });
  it('measures to the pieces of the road, not only to its corners, and not past its ends', () => {
    const corners = [p(38.4, 27.1), p(38.5, 27.1)];
    expect(pathWithRequiredWaypoints(corners, corners[0], [p(38.45, 27.102)], corners[1])).toBe(corners);
    const behind = p(38.397, 27.1); // 334 m before the start
    expect(pathWithRequiredWaypoints(corners, corners[0], [behind], corners[1])).toEqual([corners[0], behind, corners[1]]);
  });
  it('is a straight line without a road', () => {
    expect(pathWithRequiredWaypoints(undefined, from, [], to)).toEqual([from, to]);
  });
});

describe('dedupeRouteWaypoints', () => {
  it('puts the stops in the order of the road, once, and without the end', () => {
    const at = (point: { latitude: number; longitude: number }, offset: number) => ({ ...point, offset });
    expect(dedupeRouteWaypoints([at(road[2], 200), at(road[1], 100), at(road[1], 150), at(road[3], 300)], road[3])).toEqual([at(road[1], 100), at(road[2], 200)]);
  });
});

describe('offsetDisplayPoint: passengers at one stop stand around it', () => {
  it('leaves a single one where it is', () => {
    expect(offsetDisplayPoint(road[0], 0, 1)).toBe(road[0]);
  });
  it('puts two on opposite sides, 30 metres from the stop', () => {
    const [a, b] = [0, 1].map((index) => offsetDisplayPoint(road[0], index, 2));
    expect(distanceBetweenMeters(a, road[0])).toBeCloseTo(30, 1);
    expect(distanceBetweenMeters(a, b)).toBeCloseTo(60, 1);
  });
});

it('clamp and coordinateText', () => {
  expect([clamp(-1, 0, 5), clamp(3, 0, 5), clamp(9, 0, 5)]).toEqual([0, 3, 5]);
  expect(coordinateText(p(38.4, 27.123456))).toBe('38.40000, 27.12346');
  expect(coordinateText(null)).toBe('—');
});
