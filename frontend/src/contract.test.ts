import { describe, expect, it } from 'vitest';
import contract from '../../docs/openapi.json';
import types from './types/api.ts?raw';

/** The screens may only expect what the server promises in docs/openapi.json. ApiContractIT checks the other half: that the server keeps it. */
const schemas = contract.components.schemas as Record<string, { properties?: Record<string, unknown> }>;
const paths = contract.paths as Record<string, Record<string, unknown>>;
const code = import.meta.glob<string>(['./**/*.{ts,tsx}', '!./**/*.test.ts'], { query: '?raw', import: 'default', eager: true });

/** Other names on the two sides. The rest has the same name, with DTO at the end. */
const NAMES: Record<string, string | null> = {
  LoginPayload: 'AuthLoginRequestDTO',
  RegisterPayload: 'AuthRegisterRequestDTO',
  LoginResponse: null, // the contract has no fields for it
  ProfileResponse: 'MeResponseDTO',
  DriverCommuteLocationPayload: 'DriverCommuteLocationRequestDTO',
  RouteDraftPayload: 'RouteOfferRequestDTO',
  RouteCandidatePayload: 'RouteCandidateRequestDTO',
  PlaceResult: 'PlaceDTO',
  RouteMatchPayload: 'RouteMatchRequestDTO',
  RideRequestCreatePayload: 'RideRequestCreateRequestDTO',
  StopSuggestionPayload: 'StopSuggestionRequestDTO',
  PassengerIntentRequestPayload: 'PassengerIntentRequestDTO',
  DriverPassengerIntent: null, // comes on the live line, not over HTTP
};

describe('the screens and the contract', () => {
  const interfaces = [...types.matchAll(/export interface (\w+) \{([\s\S]*?)\n\}/g)].map(([, name, body]) => ({
    name, fields: [...body.matchAll(/^ {2}(\w+)\??:/gm)].map(([, field]) => field),
  }));

  it('finds the types', () => {
    expect(interfaces.length).toBeGreaterThan(20);
    expect(interfaces.every(({ fields }) => fields.length > 0)).toBe(true);
  });

  it.each(interfaces)('$name has only fields the server knows', ({ name, fields }) => {
    const schema = name in NAMES ? NAMES[name] : `${name}DTO`;
    if (schema === null) return;
    expect(schemas[schema], `${schema} is not in the contract, give ${name} a line in NAMES`).toBeDefined();
    expect(fields.filter((field) => !(field in (schemas[schema].properties ?? {})))).toEqual([]);
  });

  it('every call goes to an address of the server', () => {
    const calls = Object.entries(code).flatMap(([file, text]) => (
      [...text.matchAll(/\bapi\s*\.(get|post|put|patch|delete)(?:<[\s\S]*?>)?\(\s*(?:'([^']*)'|`([^`]*)`)/g)].map((found) => ({ file, method: found[1], path: (found[2] ?? found[3]).replace(/\$\{[^}]*\}/g, '{}') }))
    ));
    expect(calls.length).toBeGreaterThan(50);
    const known = Object.entries(paths).flatMap(([path, methods]) => Object.keys(methods).map((method) => `${method} ${path.replace(/\{[^}]*\}/g, '{}')}`));
    expect(calls.filter(({ method, path }) => !known.includes(`${method} ${path}`))).toEqual([]);
  });
});
