import { type AppMode } from '../types/api';

export function resolveContext(mode: AppMode) {
  return mode === 'corporate' ? 'COMPANY' : 'INDIVIDUAL';
}
