import type { IFrame } from '@stomp/stompjs';
import { beforeEach, expect, it, vi } from 'vitest';
import { getStompClient } from '../../lib/websocket';
import { listen } from './topic';

const client = getStompClient();
let asked: string[] = [];

beforeEach(() => {
  asked = [];
  vi.spyOn(client, 'activate').mockImplementation(() => undefined);
  vi.spyOn(client, 'subscribe').mockImplementation((topic) => {
    asked.push(topic);
    return { id: topic, unsubscribe: () => undefined };
  });
});
const connect = () => client.onConnect({} as IFrame);

it('one listener that ends does not take the others with it', () => {
  const endFirst = listen('/first', () => undefined);
  const endSecond = listen('/second', () => undefined);
  connect();
  expect(asked).toEqual(['/first', '/second']);
  endFirst();
  asked = [];
  connect();
  expect(asked).toEqual(['/second']);
  endSecond();
  asked = [];
  connect();
  expect(asked).toEqual([]);
});
