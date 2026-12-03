import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';

const css = readFileSync(resolve(__dirname, 'effects.css'), 'utf8');

/** Returns the body of the first `@media (prefers-reduced-motion: reduce)` block, or '' if absent. */
function reducedMotionBlock(source: string): string {
  const start = source.indexOf('@media (prefers-reduced-motion: reduce)');
  if (start === -1) return '';
  const open = source.indexOf('{', start);
  let depth = 0;
  for (let i = open; i < source.length; i++) {
    if (source[i] === '{') depth++;
    if (source[i] === '}') {
      depth--;
      if (depth === 0) return source.slice(open + 1, i);
    }
  }
  return '';
}

/** Returns the declarations of the rule whose selector list names `selector`, or '' if none does. */
function declarationsFor(source: string, selector: string): string {
  for (const rule of source.matchAll(/([^{}]+)\{([^}]*)\}/g)) {
    const selectors = rule[1].split(',').map((s) => s.trim());
    if (selectors.includes(selector)) return rule[2];
  }
  return '';
}

describe('effects.css reduced motion', () => {
  const block = reducedMotionBlock(css);

  it.each(['.reveal', '.page-enter', '.status-badge-in'])(
    'turns off the entrance animation of %s inside the reduced-motion block',
    (selector) => {
      expect(declarationsFor(block, selector)).toMatch(/animation:\s*none\s*;/);
    },
  );
});
