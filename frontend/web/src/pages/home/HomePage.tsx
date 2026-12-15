import { useState } from 'react';
import { UserRound } from 'lucide-react';
import { Link, useNavigate } from 'react-router';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { AccountCard } from '@/design/AccountCard';
import { GlassPanel } from '@/design/GlassPanel';
import { Reveal } from '@/design/motion';
import { type AccountType, type DailyLimit } from '@/lib/api-types';
import { bff } from '@/lib/bff-client';
import { formatCents } from '@/lib/money';
import { problemMessage } from '@/lib/problem';
import { loadMe, useSession } from '@/lib/session';
import { BalanceSummary } from '@/components/BalanceSummary';
import { EntryList } from '@/components/entries/EntryList';
import { LoadError } from '@/components/LoadError';
import { NO_ACCOUNT, useHome } from './use-home';

const usedPercent = (limit: DailyLimit | null): number =>
  !limit || limit.limit <= 0 ? 0 : Math.min(100, Math.round((limit.used / limit.limit) * 100));

/** Home: balance, the card of the account type, shortcuts, daily limit and latest entries. */
export function HomePage() {
  const session = useSession();
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const hasAccount = session.account !== null;

  const query = useHome(hasAccount);
  const failed = query.isError;
  const home = query.data ?? (hasAccount ? null : NO_ACCOUNT);

  const openAccount = async () => {
    if (busy) return;
    setBusy(true);
    setError(null);
    try {
      await bff('/bff/accounts', { method: 'POST', body: {} });
      await loadMe();
      await query.refetch();
    } catch (caught) {
      setError(problemMessage(caught, 'Não foi possível abrir a conta.'));
    } finally {
      setBusy(false);
    }
  };

  const firstName = session.customer?.name.trim().split(/\s+/)[0] ?? '';
  const account = home?.account ?? null;
  const limit = home?.dailyLimit ?? null;
  const percent = usedPercent(limit);
  const suggestions = home?.suggestions ?? [];

  return (
    <div>
      <h1 className="font-heading text-3xl font-bold tracking-[-0.03em] lg:text-4xl">Início</h1>
      {/* From the session, known before the home loads: the greeting never pushes the content down. */}
      <p className="mt-1 mb-6 text-sm text-muted-foreground">
        {firstName ? `Olá, ${firstName}` : 'Olá'}
      </p>
      {failed ? (
        <div>
          <LoadError onRetry={() => void query.refetch()} />
        </div>
      ) : null}
      {home === null && !failed ? (
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-12" aria-busy="true">
          <Skeleton className="h-56 rounded-2xl lg:col-span-8" />
          <Skeleton className="h-56 rounded-2xl lg:col-span-4" />
          <Skeleton className="h-28 rounded-2xl lg:col-span-4" />
          <Skeleton className="h-28 rounded-2xl lg:col-span-8" />
          <Skeleton className="h-72 rounded-2xl lg:col-span-12" />
        </div>
      ) : null}
      {home !== null ? (
        <>
          {account ? (
            <div className="grid grid-cols-1 gap-4 lg:grid-cols-12 lg:gap-4">
              <Reveal className="lg:col-span-8" band="balance">
                <GlassPanel className="flex h-full flex-col justify-center p-5 lg:p-6">
                  <div className="mb-5">
                    <BalanceSummary account={account} />
                  </div>
                  <div className="flex gap-2">
                    <Button asChild className="flex-1">
                      <Link to="/transferir">Transferir</Link>
                    </Button>
                    <Button asChild variant="outline" className="flex-1">
                      <Link to="/extrato">Extrato</Link>
                    </Button>
                  </div>
                </GlassPanel>
              </Reveal>
              <Reveal
                delay={0.08}
                className="flex items-center justify-center py-2 lg:col-span-4 lg:py-0"
                band="card"
              >
                <AccountCard type={account.type as AccountType} size="lg" />
              </Reveal>
              {limit ? (
                <Reveal
                  delay={0.16}
                  className={suggestions.length > 0 ? 'lg:col-span-4' : 'lg:col-span-12'}
                  band="limit"
                >
                  <GlassPanel className="h-full p-5">
                    <span className="text-xs tracking-wide text-muted-foreground uppercase">
                      Limite diário · {formatCents(limit.used)} de {formatCents(limit.limit)}
                    </span>
                    <div
                      role="progressbar"
                      aria-label="Limite diário usado"
                      aria-valuemin={0}
                      aria-valuemax={100}
                      aria-valuenow={percent}
                      className="mt-3 h-1 rounded-full bg-line"
                    >
                      <div
                        data-testid="limit-fill"
                        className="h-1 rounded-full bg-foreground"
                        style={{ width: `${percent}%` }}
                      />
                    </div>
                  </GlassPanel>
                </Reveal>
              ) : null}
              {suggestions.length > 0 ? (
                <Reveal
                  delay={0.2}
                  className={limit ? 'lg:col-span-8' : 'lg:col-span-12'}
                  band="suggestions"
                >
                  <GlassPanel className="h-full px-5 py-4">
                    <h2 className="mb-3 font-heading text-base font-semibold">Enviar de novo</h2>
                    <ul className="flex gap-4 overflow-x-auto pb-1">
                      {suggestions.map((suggestion) => (
                        <li key={suggestion.ref} className="shrink-0">
                          <button
                            type="button"
                            aria-label={`Transferir para ${suggestion.name}`}
                            onClick={() =>
                              void navigate('/transferir', {
                                state: {
                                  suggestion: suggestion.ref,
                                  intentRef: suggestion.intentRef,
                                },
                              })
                            }
                            className="flex w-20 flex-col items-center gap-2 rounded-xl p-1 text-center"
                          >
                            <span className="grid size-12 place-items-center rounded-full bg-glass-strong">
                              <UserRound aria-hidden="true" className="size-6" strokeWidth={1.8} />
                            </span>
                            <span className="w-full truncate text-xs">{suggestion.name}</span>
                          </button>
                        </li>
                      ))}
                    </ul>
                  </GlassPanel>
                </Reveal>
              ) : null}
              <Reveal delay={0.24} className="lg:col-span-12" band="entries">
                <GlassPanel className="px-5 py-4">
                  <h2 className="mb-1 font-heading text-base font-semibold">Últimos lançamentos</h2>
                  {home.latestEntries.length > 0 ? (
                    <EntryList entries={home.latestEntries} detail="home" />
                  ) : (
                    <p className="py-2 text-sm text-muted-foreground">Nenhum lançamento ainda.</p>
                  )}
                </GlassPanel>
              </Reveal>
            </div>
          ) : (
            <GlassPanel className="max-w-xl p-6">
              <h2 className="mb-2 font-heading text-lg font-semibold">Você ainda não tem conta</h2>
              <p className="mb-5 text-sm text-muted-foreground">
                Abra uma conta para transferir. O bônus de boas-vindas vale só para a primeira
                conta.
              </p>
              {error ? (
                <p role="alert" className="mb-4 text-sm text-negative">
                  {error}
                </p>
              ) : null}
              <Button type="button" disabled={busy} onClick={() => void openAccount()}>
                Abrir conta
              </Button>
            </GlassPanel>
          )}
        </>
      ) : null}
    </div>
  );
}
