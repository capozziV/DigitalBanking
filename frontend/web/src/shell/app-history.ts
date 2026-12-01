import { createContext, useContext, useEffect, useRef } from 'react';
import { useLocation, useNavigationType } from 'react-router';

/** Whether the app has an earlier entry of its own to go back to. */
export const AppHistoryContext = createContext<() => boolean>(() => false);

export function useCanGoBack(): () => boolean {
  return useContext(AppHistoryContext);
}

/**
 * Follows the app's own history: the first address opened is position 0, a PUSH goes one further,
 * a REPLACE (a redirect included) keeps the position and a POP returns to the position of the
 * entry it lands on. There is something to go back to only past position 0. Position is kept
 * per location key, so it does not depend on the browser's history state.
 */
export function useAppHistory(): () => boolean {
  const { key } = useLocation();
  const type = useNavigationType();
  const positions = useRef(new Map<string, number>());
  const current = useRef(0);
  const last = useRef<string | null>(null);

  useEffect(() => {
    if (last.current === key) return;
    const known = positions.current.get(key);
    if (last.current === null) current.current = 0;
    else if (type === 'PUSH') current.current += 1;
    else if (type === 'POP' && known !== undefined) current.current = known;
    positions.current.set(key, current.current);
    last.current = key;
  }, [key, type]);
  return () => current.current > 0;
}
