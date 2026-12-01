import { CountUp } from '@/design/motion';
import { accountTypeLabel, type AccountSummary } from '@/lib/api-types';
import { formatCents } from '@/lib/money';

/**
 * The balance in the highlight (it can be negative) and, below, the available balance (balance
 * plus overdraft). Highlighting the available balance read as money in the account.
 */
export function BalanceSummary({ account }: { account: AccountSummary }) {
  return (
    <>
      <span className="text-xs tracking-wide text-muted-foreground uppercase">Saldo</span>
      <strong
        data-testid="balance"
        className="mt-1 mb-1 block font-heading text-4xl font-bold tracking-[-0.04em] tabular-nums"
      >
        <CountUp cents={account.balance} />
      </strong>
      <span data-testid="available-balance" className="block text-sm text-muted-foreground">
        Conta {accountTypeLabel(account.type)} · Saldo disponível{' '}
        {formatCents(account.availableBalance)}
      </span>
    </>
  );
}
