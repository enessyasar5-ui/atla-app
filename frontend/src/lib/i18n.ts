import { useCallback } from 'react';
import { useAppStore } from '../store/app-store';
import type { Language } from '../types/api';
import { EN } from './translations';

/**
 * Kaynak-metin-anahtarlı basit i18n.
 *
 * Tasarım: arayüzdeki metinler Türkçe yazıldı. `t('Türkçe metin')` çağrısı
 * - dil TR ise metni olduğu gibi döndürür,
 * - dil EN ise `EN` sözlüğünden İngilizce karşılığını döndürür; karşılık yoksa
 *   güvenli geri-düşüş olarak Türkçeyi döndürür (ekran asla boş kalmaz).
 *
 * Parametre desteği: `t('Merhaba {ad}', { ad: 'Enes' })`. Sözlükte hem TR hem
 * EN tarafında `{ad}` yer tutucusu kullanılabilir.
 */

type Params = Record<string, string | number>;

function interpolate(template: string, params?: Params): string {
  if (!params) return template;
  return template.replace(/\{(\w+)\}/g, (match, key: string) =>
    key in params ? String(params[key]) : match,
  );
}

export function translate(text: string, lang: Language, params?: Params): string {
  const resolved = lang === 'EN' ? EN[text] ?? text : text;
  return interpolate(resolved, params);
}

export type TFunction = (text: string, params?: Params) => string;

/** React bileşenleri için: dil değişince yeniden render olur. `t` yalnız dil değişince değişir, etkilerin listesine güvenle yazılır. */
export function useT(): TFunction {
  const language = useAppStore((state) => state.language);
  return useCallback((text: string, params?: Params) => translate(text, language, params), [language]);
}

/**
 * React dışı bağlamlar (api.ts, websocket.ts gibi) için. Reaktif değildir;
 * çağrı anındaki dil ayarını okur — anlık üretilen mesajlar için yeterlidir.
 */
export function t(text: string, params?: Params): string {
  return translate(text, useAppStore.getState().language, params);
}
