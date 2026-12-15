import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { MAX_CONTACT_NAME } from '@/lib/api-types';
import { formatCents } from '@/lib/money';
import { displayPhone } from '@/lib/phone';

export interface ContactChoice {
  save: boolean;
  name: string;
  onSaveChange: (save: boolean) => void;
  onNameChange: (name: string) => void;
}

/** The name to save, trimmed, or `null` when it is empty or longer than the contact name allows. */
export function validContactName(name: string): string | null {
  const trimmed = name.trim();
  return trimmed.length > 0 && trimmed.length <= MAX_CONTACT_NAME ? trimmed : null;
}

/** Step 3: the name and the amount to be checked before anything is sent. */
export function ConfirmStep({
  recipientName,
  phone,
  cents,
  busy,
  contact,
  onBack,
  onConfirm,
}: {
  recipientName: string;
  /** The phone the customer typed; `null` for a suggestion, whose phone is never known here. */
  phone: string | null;
  cents: number;
  busy: boolean;
  /** Present only when the recipient may be saved as a contact. */
  contact?: ContactChoice;
  onBack: () => void;
  onConfirm: () => void;
}) {
  return (
    <div className="flex flex-col gap-6">
      <h2 className="font-heading text-3xl leading-[1.05] font-bold sm:text-4xl tracking-[-0.035em]">
        Confirme o envio
      </h2>
      <dl className="flex flex-col gap-4">
        <div className="flex flex-col gap-1">
          <dt className="text-xs text-muted-foreground">Você vai enviar</dt>
          <dd className="font-heading text-4xl font-bold tracking-[-0.035em] tabular-nums">
            {formatCents(cents)}
          </dd>
        </div>
        <div className="flex flex-col gap-1">
          <dt className="text-xs text-muted-foreground">para</dt>
          <dd className="text-xl font-semibold tracking-[-0.02em]">{recipientName}</dd>
          {phone ? (
            <dd className="text-sm text-muted-foreground tabular-nums">{displayPhone(phone)}</dd>
          ) : null}
        </div>
      </dl>
      {contact ? <SaveContactOption busy={busy} choice={contact} /> : null}
      <div className="flex gap-3">
        <Button
          type="button"
          variant="secondary"
          size="lg"
          disabled={busy}
          onClick={onBack}
          className="h-[46px] flex-1 text-base"
        >
          Voltar
        </Button>
        <Button
          type="button"
          size="lg"
          disabled={busy || (contact?.save === true && validContactName(contact.name) === null)}
          onClick={onConfirm}
          className="h-[46px] flex-[2] text-base"
        >
          {busy ? 'Enviando…' : 'Confirmar'}
        </Button>
      </div>
    </div>
  );
}

function SaveContactOption({ choice, busy }: { choice: ContactChoice; busy: boolean }) {
  const invalid = choice.save && validContactName(choice.name) === null;
  return (
    <div className="flex flex-col gap-3 rounded-xl border border-line bg-glass px-4 py-3">
      <label className="flex items-center gap-3 text-sm font-medium">
        <input
          type="checkbox"
          checked={choice.save}
          disabled={busy}
          onChange={(event) => choice.onSaveChange(event.target.checked)}
          className="size-4 accent-[var(--color-accent-1)]"
        />
        Salvar como contato
      </label>
      {choice.save ? (
        <div className="flex flex-col gap-2">
          <Label htmlFor="save-contact-name">Nome do contato</Label>
          <Input
            id="save-contact-name"
            value={choice.name}
            autoComplete="off"
            disabled={busy}
            aria-invalid={invalid}
            aria-describedby={invalid ? 'save-contact-name-error' : undefined}
            onChange={(event) => choice.onNameChange(event.target.value)}
          />
          {invalid ? (
            <p id="save-contact-name-error" className="text-sm text-negative">
              Informe um nome de 1 a {MAX_CONTACT_NAME} caracteres.
            </p>
          ) : null}
        </div>
      ) : null}
    </div>
  );
}
