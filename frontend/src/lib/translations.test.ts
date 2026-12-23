import { expect, it } from 'vitest';
import { EN } from './translations';

const files = import.meta.glob<string>(['../**/*.{ts,tsx}', '!../**/*.test.ts', '!./translations/**', '!./i18n.ts'], { query: '?raw', import: 'default', eager: true });
const texts = Object.entries(files).flatMap(([file, code]) => (
  [...code.matchAll(/\bt\(\s*(?:'((?:[^'\\]|\\.)*)'|"((?:[^"\\]|\\.)*)")/g)].map((found) => ({ file, text: (found[1] ?? found[2]).replace(/\\'/g, "'") }))
));

it('finds the texts of the app', () => {
  expect(texts.length).toBeGreaterThan(300);
});

it('every text has an English one', () => {
  expect(texts.filter(({ text }) => !(text in EN)).map(({ file, text }) => `${file}: ${text}`)).toEqual([]);
});

it('Turkish texts have Turkish letters', () => {
  // Words that people once typed on an English keyboard. "Çok" without its letter isn't a word.
  const wrong = /\b(icin|surucu\w*|surus\w*|varis|vazgec|once|yukleni\w*|yuklene\w*|giris|cikis|kayit|sifre|sirket|ulasim|binis\w*|rotalari|secildi|sec|cok|olculdu|hazir\w*|baglanti\w*|internet baglantisini|degil|dogru|kalkis|donus|yakin|duragi|noktasi\w*)\b/i;
  expect(texts.filter(({ text }) => wrong.test(text.replace(/\{\w+\}/g, ''))).map(({ file, text }) => `${file}: ${text}`)).toEqual([]);
});
