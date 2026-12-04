import { useQuery } from '@tanstack/react-query';
import { useCallback, useEffect, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router';
import { BackButton } from '@/components/BackButton';
import { GlassPanel } from '@/design/GlassPanel';
import type { DailyLimit } from '@/lib/api-types';
import { bff } from '@/lib/bff-client';
import { formatPhone, phoneDigits } from '@/lib/phone';
import { problemMessage } from '@/lib/problem';
import { useSession } from '@/lib/session';
import { openAttempt, type TransferAttempt } from '@/lib/transfer-attempt';
import { AmountStep } from './AmountStep';
import { ConfirmStep, validContactName } from './ConfirmStep';
import { RecipientStep } from './RecipientStep';
import { StepBar } from './StepBar';
import { TransferResult } from './TransferResult';
import type { Recipient, TransferStatus, TransferStep } from './transfer-types';

/** Where the screen was opened from: a contact (its phone) or a suggestion (its opaque ref). */
interface Arrival {
  phone?: string;
  suggestion?: string;
  /** Stable handle of the suggestion (its ref changes on every Home load): the key's intention. */
  intentRef?: string;
}

interface FoundRecipient {
  name: string;
  token: string;
  /** The phone typed or taken from a contact; `null` for a suggestion. */
  phone: string | null;
  /** What identifies the intention in the Idempotency-Key slot. */
  intentRef: string;
  canSaveContact: boolean;
}

const readArrival = (state: unknown): Arrival => {
  if (typeof state !== 'object' || state === null) return {};
  const { phone, suggestion, intentRef } = state as Record<string, unknown>;
  if (typeof suggestion === 'string' && suggestion !== '') {
    return {
      suggestion,
      intentRef: typeof intentRef === 'string' && intentRef !== '' ? intentRef : suggestion,
    };
  }
  if (typeof phone === 'string' && phoneDigits(phone) !== '') return { phone: phoneDigits(phone) };
  return {};
};

interface Outcome {
  created: TransferStatus;
  attempt: TransferAttempt;
  resumed: boolean;
}

/** Transfer by phone in three steps (who, how much, confirm) and the result of the transfer. */
export function TransferPage() {
  const { email } = useSession();
  const navigate = useNavigate();
  const location = useLocation();
  const [step, setStep] = useState<TransferStep>('phone');
  const [phone, setPhone] = useState('');
  const [recipient, setRecipient] = useState<FoundRecipient | null>(null);
  const [saveContact, setSaveContact] = useState(false);
  const [contactName, setContactName] = useState('');
  const [cents, setCents] = useState(0);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [outcome, setOutcome] = useState<Outcome | null>(null);
  // State updates are not instant: this guard is what makes two fast clicks one request.
  const sending = useRef(false);

  // The available amount of today comes from the home, as the home itself shows it.
  const limit = useQuery({
    queryKey: ['transfer', 'daily-limit'],
    queryFn: async () => (await bff<{ dailyLimit: DailyLimit }>('/bff/home')).dailyLimit,
    gcTime: 0,
    staleTime: 0,
    refetchOnMount: 'always',
    retry: false,
  });

  const find = async (
    query: string,
    phoneValue: string | null,
    intentRef: string,
  ): Promise<void> => {
    if (sending.current) return;
    sending.current = true;
    setBusy(true);
    setError(null);
    try {
      const found = await bff<Recipient>(`/bff/transfers/recipient?${query}`);
      setRecipient({
        name: found.recipientName,
        token: found.recipientToken,
        phone: phoneValue,
        intentRef,
        canSaveContact: found.canSaveContact,
      });
      setSaveContact(false);
      setContactName(found.recipientName);
      setStep('amount');
    } catch (failure) {
      setError(problemMessage(failure, 'Não foi possível encontrar o destinatário.'));
    } finally {
      sending.current = false;
      setBusy(false);
    }
  };

  const lookUp = (): Promise<void> => {
    const digits = phoneDigits(phone);
    return find(`phone=${digits}`, digits, digits);
  };

  // Opened from a contact or a suggestion: the recipient is already chosen, so look it up once.
  const arrival = useRef(readArrival(location.state));
  const arrived = useRef(false);
  useEffect(() => {
    if (arrived.current) return;
    arrived.current = true;
    const { phone: contactPhone, suggestion, intentRef } = arrival.current;
    if (suggestion) {
      void find(
        `suggestion=${encodeURIComponent(suggestion)}`,
        null,
        `suggestion:${intentRef ?? suggestion}`,
      );
    } else if (contactPhone) {
      setPhone(formatPhone(contactPhone));
      void find(`phone=${contactPhone}`, contactPhone, contactPhone);
    }
    // `find` only uses refs and state setters: running on mount alone is the point.
  }, []);

  const confirm = async (): Promise<void> => {
    if (sending.current || !recipient) return;
    sending.current = true;
    setBusy(true);
    setError(null);
    // Read before the first await, so that the key and the body are of the same transfer.
    const savedName =
      recipient.canSaveContact && saveContact ? validContactName(contactName) : null;
    if (recipient.canSaveContact && saveContact && savedName === null) {
      sending.current = false;
      setBusy(false);
      return;
    }
    const body = {
      recipientToken: recipient.token,
      amount: cents,
      ...(savedName === null ? {} : { saveContact: { name: savedName } }),
    };
    const intent = { owner: email, phone: recipient.intentRef, amount: cents };
    try {
      const attempt = await openAttempt(intent);
      const created = await bff<TransferStatus>('/bff/transfers', {
        method: 'POST',
        body,
        headers: { 'Idempotency-Key': attempt.idempotencyKey },
      });
      // If the user left meanwhile, no result is mounted and the attempt stays open for the return.
      setOutcome({ created, attempt, resumed: attempt.resumed });
      setStep('result');
    } catch (failure) {
      setError(
        problemMessage(
          failure,
          'Não foi possível confirmar o envio. Tente de novo aqui ou confira o extrato.',
        ),
      );
    } finally {
      sending.current = false;
      setBusy(false);
    }
  };

  const goTo = (target: Exclude<TransferStep, 'result'>): void => {
    if (sending.current) return;
    setError(null);
    setStep(target);
  };

  const startOver = (): void => {
    setStep('phone');
    setPhone('');
    setRecipient(null);
    setSaveContact(false);
    setContactName('');
    setCents(0);
    setOutcome(null);
    setError(null);
    void limit.refetch();
  };

  // The ← goes back one step keeping what was typed; the first step and the result leave to Início.
  const previous: Partial<Record<TransferStep, Exclude<TransferStep, 'result'>>> = {
    amount: 'phone',
    confirm: 'amount',
  };
  const previousStep = previous[step];
  const back = (): void => {
    if (previousStep) goTo(previousStep);
    else void navigate('/inicio');
  };

  const changeCents = useCallback((next: number) => setCents(next), []);

  return (
    <div className="mx-auto flex w-full max-w-md flex-col gap-6">
      <BackButton
        label={previousStep ? 'Voltar ao passo anterior' : 'Voltar ao início'}
        disabled={busy}
        onBack={back}
      />
      <h1 className="sr-only">Transferir</h1>
      {step !== 'result' ? <StepBar current={step} disabled={busy} onGo={goTo} /> : null}
      <GlassPanel className="flex flex-col gap-5 p-5 sm:p-6">
        {error ? (
          <p
            role="alert"
            className="rounded-xl border border-negative/40 bg-negative/10 px-4 py-3 text-sm"
          >
            {error}
          </p>
        ) : null}
        {step === 'phone' ? (
          <RecipientStep phone={phone} busy={busy} onPhoneChange={setPhone} onNext={lookUp} />
        ) : null}
        {step === 'amount' && recipient ? (
          <AmountStep
            recipientName={recipient.name}
            phone={recipient.phone}
            cents={cents}
            onChange={changeCents}
            available={limit.data?.available ?? null}
            limit={limit.data?.limit ?? null}
            limitFailed={limit.isError}
            onContinue={() => goTo('confirm')}
          />
        ) : null}
        {step === 'confirm' && recipient ? (
          <ConfirmStep
            recipientName={recipient.name}
            phone={recipient.phone}
            cents={cents}
            busy={busy}
            contact={
              recipient.canSaveContact
                ? {
                    save: saveContact,
                    name: contactName,
                    onSaveChange: setSaveContact,
                    onNameChange: setContactName,
                  }
                : undefined
            }
            onBack={() => goTo('amount')}
            onConfirm={confirm}
          />
        ) : null}
        {step === 'result' && recipient && outcome ? (
          <TransferResult
            recipientName={recipient.name}
            cents={cents}
            created={outcome.created}
            attempt={outcome.attempt}
            resumed={outcome.resumed}
            onNew={startOver}
          />
        ) : null}
      </GlassPanel>
    </div>
  );
}
