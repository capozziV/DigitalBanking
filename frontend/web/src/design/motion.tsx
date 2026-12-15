import {
  useEffect,
  useRef,
  useState,
  useSyncExternalStore,
  type CSSProperties,
  type ReactNode,
} from 'react';
import { useLocation } from 'react-router';
import { cn } from 'cn';
import { formatCents } from '@/lib/money';

const REDUCED_MOTION = '(prefers-reduced-motion: reduce)';
const COUNT_UP_MS = 900;

const mediaQuery = (): MediaQueryList | null =>
  typeof globalThis.matchMedia === 'function' ? globalThis.matchMedia(REDUCED_MOTION) : null;

function subscribe(onChange: () => void): () => void {
  const query = mediaQuery();
  query?.addEventListener?.('change', onChange);
  return () => query?.removeEventListener?.('change', onChange);
}

/** True when the visitor asked the system to reduce motion; false where it cannot be read. */
export function usePrefersReducedMotion(): boolean {
  return useSyncExternalStore(
    subscribe,
    () => mediaQuery()?.matches ?? false,
    () => false,
  );
}

/**
 * Fades the screen in on every route change; a plain cut when motion is reduced. The first screen
 * (the page load) shows at once: there is no previous screen to transition from, and fading it in
 * would only delay the first paint of its content.
 */
export function PageTransition({ children }: { children: ReactNode }) {
  const reduced = usePrefersReducedMotion();
  const { pathname } = useLocation();
  const [firstPathname] = useState(pathname);
  const [navigated, setNavigated] = useState(false);
  if (!navigated && pathname !== firstPathname) setNavigated(true);
  if (reduced) return <div>{children}</div>;
  // Entrances are CSS animations (`effects.css`): they run on the compositor and ship no script.
  return (
    <div key={pathname} className={navigated ? 'page-enter' : undefined}>
      {children}
    </div>
  );
}

/** Soft entrance for one item; `delay` in seconds staggers a group. */
export function Reveal({
  children,
  delay = 0,
  className,
  band,
}: {
  children: ReactNode;
  delay?: number;
  className?: string;
  /** Names the block in a page grid (`data-band`), for layout and tests. */
  band?: string;
}) {
  const reduced = usePrefersReducedMotion();
  if (reduced) {
    return (
      <div className={className} data-band={band}>
        {children}
      </div>
    );
  }
  return (
    <div
      className={cn('reveal', className)}
      data-band={band}
      style={{ '--reveal-delay': `${delay}s` } as CSSProperties}
    >
      {children}
    </div>
  );
}

/**
 * Counts an amount of cents up to its value. Every frame shows a whole number of cents and the
 * last frame is always the exact value; with reduced motion the value shows at once. It is
 * `aria-busy` while it counts.
 */
export function CountUp({ cents, className }: { cents: number; className?: string }) {
  const reduced = usePrefersReducedMotion();
  const [shown, setShown] = useState(0);
  const shownRef = useRef(0);

  useEffect(() => {
    if (reduced) {
      shownRef.current = cents;
      return;
    }
    const from = shownRef.current;
    let start: number | null = null;
    let frame = requestAnimationFrame(function step(now) {
      start ??= now;
      const progress = Math.min(1, (now - start) / COUNT_UP_MS);
      const value =
        progress >= 1 ? cents : Math.round(from + (cents - from) * (1 - 2 ** (-10 * progress)));
      shownRef.current = value;
      setShown(value);
      if (progress < 1) frame = requestAnimationFrame(step);
    });
    return () => cancelAnimationFrame(frame);
  }, [cents, reduced]);

  const value = reduced ? cents : shown;
  // Busy until the last frame: assistive technology and the e2e tests wait for the final amount.
  return (
    <span className={className} aria-busy={value !== cents}>
      {formatCents(value)}
    </span>
  );
}
