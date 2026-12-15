import { resolve } from 'node:path';
import { existsSync, readFileSync } from 'node:fs';
import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { AccountCard } from '@/design/AccountCard';
import type { AccountType } from '@/lib/api-types';

// Vitest runs from `frontend/` or from `frontend/web`, depending on how it is started.
const effectsPath = ['web/src/design/effects.css', 'src/design/effects.css']
  .map((path) => resolve(process.cwd(), path))
  .find((path) => existsSync(path));
const effectsCss = readFileSync(effectsPath ?? '', 'utf8');

describe('AccountCard', () => {
  it.each<[AccountType, string]>([
    ['FREE', 'Cartão Free'],
    ['STANDARD', 'Cartão Standard'],
    ['GOLD', 'Cartão Gold'],
    ['BLACK', 'Cartão Black'],
    ['DIAMOND', 'Cartão Diamond'],
  ])('names the %s card "%s" and gives it its finish', (type, name) => {
    render(<AccountCard type={type} />);
    const card = screen.getByRole('img', { name });
    expect(card).toHaveAttribute('data-finish', type.toLowerCase());
  });

  it('shows the last four digits when given, and the size', () => {
    render(<AccountCard type="BLACK" last4="4821" size="lg" />);
    const card = screen.getByRole('img', { name: 'Cartão Black' });
    expect(card).toHaveTextContent('•••• 4821');
    expect(card).toHaveAttribute('data-size', 'lg');
  });

  it('defaults to the medium size without digits', () => {
    render(<AccountCard type="DIAMOND" />);
    const card = screen.getByRole('img', { name: 'Cartão Diamond' });
    expect(card).toHaveAttribute('data-size', 'md');
    expect(card).not.toHaveTextContent('••••');
  });

  it('can fill its container from 1024 px up, and does not by default', () => {
    const { unmount } = render(<AccountCard type="GOLD" size="lg" fillOnDesktop />);
    expect(screen.getByRole('img', { name: 'Cartão Gold' })).toHaveAttribute(
      'data-fill-desktop',
      'true',
    );
    unmount();
    render(<AccountCard type="GOLD" size="lg" />);
    expect(screen.getByRole('img', { name: 'Cartão Gold' })).not.toHaveAttribute(
      'data-fill-desktop',
    );
  });

  it('stays perfectly straight on desktop when it fills the column', () => {
    const rules = [...effectsCss.matchAll(/@media \(width >= 64rem\) \{([\s\S]*?)\n\}\n/g)]
      .map((match) => match[1])
      .join('\n');
    const fillRule = rules.slice(rules.indexOf("[data-fill-desktop='true']"));
    expect(fillRule).toContain('--card-width: 100cqw');
    expect(fillRule).toContain('--card-tilt-x: 0deg');
    expect(fillRule).toContain('--card-tilt-y: 0deg');
    expect(fillRule).toContain('transform: none');
    expect(fillRule).toContain('animation: none');
    expect(fillRule).not.toContain('card-float-fill');
    expect(effectsCss).not.toContain('@keyframes card-float-fill');
  });

  it('can shrink on phones while keeping its size from 1024 px up', () => {
    render(<AccountCard type="BLACK" size="lg" compactOnPhone />);
    const card = screen.getByRole('img', { name: 'Cartão Black' });
    expect(card).toHaveAttribute('data-size', 'lg');
    expect(card).toHaveAttribute('data-compact-phone', 'true');
  });

  it('keeps its size on phones by default', () => {
    render(<AccountCard type="BLACK" size="lg" />);
    expect(screen.getByRole('img', { name: 'Cartão Black' })).not.toHaveAttribute(
      'data-compact-phone',
    );
  });
});
