import { Pencil, Trash2, UserRound } from 'lucide-react';
import { useEffect, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { LoadError } from '@/components/LoadError';
import { Button } from '@/components/ui/button';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Skeleton } from '@/components/ui/skeleton';
import { GlassPanel } from '@/design/GlassPanel';
import { Reveal } from '@/design/motion';
import { MAX_CONTACT_NAME, type ContactDTO } from '@/lib/api-types';
import { bff } from '@/lib/bff-client';
import { displayPhone, phoneDigits } from '@/lib/phone';
import { problemMessage } from '@/lib/problem';

type Editing = { kind: 'rename' | 'delete'; contact: ContactDTO } | null;

/** The contacts the customer saved: send money to one, change the name or delete it. */
export function ContactsPage() {
  const navigate = useNavigate();
  const [contacts, setContacts] = useState<ContactDTO[] | null>(null);
  const [failed, setFailed] = useState(false);
  const [version, setVersion] = useState(0);
  const [editing, setEditing] = useState<Editing>(null);

  useEffect(() => {
    let current = true;
    bff<{ contacts: ContactDTO[] }>('/bff/contacts').then(
      (answer) => {
        if (!current) return;
        setContacts(answer.contacts);
        setFailed(false);
      },
      () => {
        if (current) setFailed(true);
      },
    );
    return () => {
      current = false;
    };
  }, [version]);

  const transferTo = (contact: ContactDTO): void => {
    void navigate('/transferir', { state: { phone: phoneDigits(displayPhone(contact.phone)) } });
  };

  return (
    <div className="mx-auto w-full max-w-2xl">
      <h1 className="mb-6 font-heading text-3xl font-bold tracking-[-0.03em] lg:text-4xl">
        Contatos
      </h1>
      {failed ? (
        <LoadError
          onRetry={() => {
            setFailed(false);
            setVersion((value) => value + 1);
          }}
        />
      ) : null}
      {contacts === null && !failed ? (
        <div className="flex flex-col gap-3" aria-busy="true">
          <Skeleton className="h-16 rounded-2xl" />
          <Skeleton className="h-16 rounded-2xl" />
        </div>
      ) : null}
      {contacts !== null && contacts.length === 0 ? (
        <GlassPanel className="p-6">
          <p className="mb-1 font-heading text-lg font-semibold">Nenhum contato ainda.</p>
          <p className="text-sm text-muted-foreground">
            Ao transferir para um celular que você digitou, marque Salvar como contato para achá-lo
            aqui da próxima vez.
          </p>
        </GlassPanel>
      ) : null}
      {contacts !== null && contacts.length > 0 ? (
        <Reveal>
          <GlassPanel className="px-2 py-2">
            <ul className="flex flex-col">
              {contacts.map((contact) => (
                <li
                  key={contact.id}
                  className="flex items-center gap-1 rounded-xl px-2 py-1 hover:bg-glass"
                >
                  <button
                    type="button"
                    aria-label={`Transferir para ${contact.name}`}
                    onClick={() => transferTo(contact)}
                    className="flex min-w-0 flex-1 items-center gap-3 rounded-lg px-1 py-2 text-left"
                  >
                    <span className="grid size-10 shrink-0 place-items-center rounded-full bg-glass-strong">
                      <UserRound aria-hidden="true" className="size-5" strokeWidth={1.8} />
                    </span>
                    <span className="flex min-w-0 flex-col">
                      <span className="truncate font-semibold">{contact.name}</span>
                      <span className="text-sm text-muted-foreground tabular-nums">
                        {displayPhone(contact.phone)}
                      </span>
                    </span>
                  </button>
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon"
                    aria-label={`Editar nome de ${contact.name}`}
                    onClick={() => setEditing({ kind: 'rename', contact })}
                  >
                    <Pencil aria-hidden="true" />
                  </Button>
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon"
                    aria-label={`Apagar ${contact.name}`}
                    onClick={() => setEditing({ kind: 'delete', contact })}
                  >
                    <Trash2 aria-hidden="true" />
                  </Button>
                </li>
              ))}
            </ul>
          </GlassPanel>
        </Reveal>
      ) : null}

      {editing?.kind === 'rename' ? (
        <RenameDialog
          contact={editing.contact}
          onClose={() => setEditing(null)}
          onRenamed={(renamed) => {
            setContacts(
              (list) => list?.map((item) => (item.id === renamed.id ? renamed : item)) ?? list,
            );
            setEditing(null);
          }}
        />
      ) : null}
      {editing?.kind === 'delete' ? (
        <DeleteDialog
          contact={editing.contact}
          onClose={() => setEditing(null)}
          onDeleted={(id) => {
            setContacts((list) => list?.filter((item) => item.id !== id) ?? list);
            setEditing(null);
          }}
        />
      ) : null}
    </div>
  );
}

function RenameDialog({
  contact,
  onClose,
  onRenamed,
}: {
  contact: ContactDTO;
  onClose: () => void;
  onRenamed: (contact: ContactDTO) => void;
}) {
  const [name, setName] = useState(contact.name);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const trimmed = name.trim();
  const valid = trimmed.length > 0 && trimmed.length <= MAX_CONTACT_NAME;

  const submit = async (event: FormEvent): Promise<void> => {
    event.preventDefault();
    if (!valid || busy) return;
    setBusy(true);
    setError(null);
    try {
      onRenamed(
        await bff<ContactDTO>(`/bff/contacts/${encodeURIComponent(contact.id)}`, {
          method: 'PATCH',
          body: { name: trimmed },
        }),
      );
    } catch (caught) {
      setError(problemMessage(caught, 'Não foi possível salvar o nome.'));
      setBusy(false);
    }
  };

  return (
    <Dialog open onOpenChange={(open) => (open ? undefined : onClose())}>
      <DialogContent showCloseButton={false}>
        <form onSubmit={(event) => void submit(event)} noValidate className="grid gap-5">
          <DialogHeader>
            <DialogTitle>Editar contato</DialogTitle>
            <DialogDescription>{displayPhone(contact.phone)}</DialogDescription>
          </DialogHeader>
          <div className="flex flex-col gap-2">
            <Label htmlFor="contact-name">Nome do contato</Label>
            <Input
              id="contact-name"
              value={name}
              maxLength={MAX_CONTACT_NAME + 20}
              autoComplete="off"
              aria-invalid={!valid}
              onChange={(event) => setName(event.target.value)}
            />
            {!valid ? (
              <p className="text-sm text-negative">
                Informe um nome de 1 a {MAX_CONTACT_NAME} caracteres.
              </p>
            ) : null}
          </div>
          {error ? (
            <p role="alert" className="text-sm text-negative">
              {error}
            </p>
          ) : null}
          <DialogFooter showCloseButton={false}>
            <Button type="button" variant="secondary" disabled={busy} onClick={onClose}>
              Cancelar
            </Button>
            <Button type="submit" disabled={!valid || busy}>
              {busy ? 'Salvando…' : 'Salvar'}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}

function DeleteDialog({
  contact,
  onClose,
  onDeleted,
}: {
  contact: ContactDTO;
  onClose: () => void;
  onDeleted: (id: string) => void;
}) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const remove = async (): Promise<void> => {
    if (busy) return;
    setBusy(true);
    setError(null);
    try {
      await bff(`/bff/contacts/${encodeURIComponent(contact.id)}`, { method: 'DELETE' });
      onDeleted(contact.id);
    } catch (caught) {
      setError(problemMessage(caught, 'Não foi possível apagar o contato.'));
      setBusy(false);
    }
  };

  return (
    <Dialog open onOpenChange={(open) => (open ? undefined : onClose())}>
      <DialogContent showCloseButton={false}>
        <DialogHeader>
          <DialogTitle>Apagar contato</DialogTitle>
          <DialogDescription>
            {contact.name} sai da sua lista de contatos. Você ainda pode transferir para o celular
            dela e salvar de novo.
          </DialogDescription>
        </DialogHeader>
        {error ? (
          <p role="alert" className="text-sm text-negative">
            {error}
          </p>
        ) : null}
        <DialogFooter showCloseButton={false}>
          <Button type="button" variant="secondary" disabled={busy} onClick={onClose}>
            Cancelar
          </Button>
          <Button type="button" variant="destructive" disabled={busy} onClick={() => void remove()}>
            {busy ? 'Apagando…' : 'Apagar'}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
