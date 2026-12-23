import { useEffect, useRef, useState } from 'react';
import { fetchPlace, searchPlaces } from '../../lib/api';
import type { LatLng } from '../../lib/geo';
import type { PlaceSuggestion } from '../../types/api';

const newSession = () => (typeof crypto !== 'undefined' && 'randomUUID' in crypto
  ? crypto.randomUUID()
  : `${Date.now()}-${Math.random().toString(36).slice(2)}`);

/**
 * Address search while the person types. One word is asked once, 300 ms after the last key.
 * Google counts a search and the choice after it as one, if both have the same session number. So the number changes only after a choice.
 */
export function useAddressSearch({ near, onNothing, onError }: { near: LatLng; onNothing: () => void; onError: () => void }) {
  const [query, setQuery] = useState('');
  const [found, setFound] = useState<{ query: string; items: PlaceSuggestion[] }>({ query: '', items: [] });
  const session = useRef<string | null>(null);
  const chosen = useRef(''); // the name of a chosen address stands in the field, it is no new search
  const stopSearch = useRef(() => {});
  const latest = useRef({ near, onNothing, onError });
  const text = query.trim();

  useEffect(() => {
    latest.current = { near, onNothing, onError };
  });

  useEffect(() => {
    if (text.length < 2 || text === chosen.current) return undefined;
    let old = false;
    const timer = window.setTimeout(() => {
      session.current ??= newSession();
      searchPlaces(text, session.current, latest.current.near)
        .then((items) => {
          if (old) return;
          setFound({ query: text, items });
          if (items.length === 0) latest.current.onNothing();
        })
        .catch(() => { if (!old) latest.current.onError(); });
    }, 300);
    stopSearch.current = () => {
      old = true;
      window.clearTimeout(timer);
    };
    return stopSearch.current;
  }, [text]);

  function type(next: string) {
    chosen.current = '';
    setQuery(next);
  }

  async function choose(suggestion: PlaceSuggestion) {
    setFound({ query: '', items: [] });
    stopSearch.current(); // the text may stay the same, then nothing else would stop it
    chosen.current = suggestion.primaryText.trim();
    setQuery(suggestion.primaryText);
    session.current ??= newSession();
    try {
      return await fetchPlace(suggestion.placeId, session.current);
    } finally {
      session.current = null;
    }
  }

  return { query, type, choose, suggestions: text.length < 2 ? [] : found.items };
}
