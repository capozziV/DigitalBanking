import { expect, test, type APIRequestContext, type Page } from '@playwright/test';
import {
  chooseRecipient,
  completeProfile,
  eventually,
  expectNoRawIds,
  openAccount,
  signUp,
  typeAmount,
  uniqueEmail,
  uniquePhoneDigits,
} from './support';

// Tokens of the local mock-oauth2-server, as infra/local/auth/token.sh asks for them. With the `apps` profile the `iss`
// has to be the one the containers know, hence the Host header.
const TOKEN_URL = process.env['E2E_TOKEN_URL'] ?? 'http://127.0.0.1:8090/default/token';
const TOKEN_HOST = process.env['MOCK_OAUTH2_HOST'] ?? 'mock-oauth2-server:8080';
const UUID = /[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/i;

interface Counterpart {
  name: string;
  phone: string;
  /** Empties the account and closes it, as the owner does through the API. */
  close(): Promise<void>;
}

async function userToken(
  request: APIRequestContext,
  sub: string,
  groups?: string,
): Promise<string> {
  const response = await request.post(TOKEN_URL, {
    // Any secret works for the mock; the client id is the one of the web app.
    headers: { Host: TOKEN_HOST, Authorization: `Basic ${btoa('web:local-secret')}` },
    form: {
      grant_type: 'password',
      username: sub,
      password: 'unused',
      ...(groups ? { user_groups: groups } : {}),
    },
  });
  expect(response.ok(), `token: ${response.status()}`).toBe(true);
  return ((await response.json()) as { access_token: string }).access_token;
}

/**
 * A second customer with an open account, made through the APIs (no browser): the person the owner sends money to.
 * The recipient needs no session of its own in the web app.
 */
async function createCounterpart(request: APIRequestContext, name: string): Promise<Counterpart> {
  const sub = crypto.randomUUID();
  const phone = uniquePhoneDigits();
  const token = await userToken(request, sub);
  const auth = { Authorization: `Bearer ${token}` };

  const customer = await request.post('/customers', {
    headers: auth,
    data: { name, email: `e2e-${sub}@example.test`, phone: `+55${phone}` },
  });
  expect(customer.ok(), `customer: ${customer.status()}`).toBe(true);
  const account = await request.post('/accounts', {
    headers: { ...auth, 'Idempotency-Key': crypto.randomUUID() },
  });
  expect(account.ok(), `account: ${account.status()}`).toBe(true);
  const { id } = (await account.json()) as { id: string };

  return {
    name,
    phone,
    async close() {
      const admin = await userAdminToken(request);
      const balance = (await (
        await request.get(`/accounts/${id}`, { headers: { Authorization: `Bearer ${admin}` } })
      ).json()) as { balance: number };
      if (balance.balance > 0) {
        const debit = await request.post(`/accounts/${id}/debits`, {
          headers: { Authorization: `Bearer ${admin}`, 'Idempotency-Key': crypto.randomUUID() },
          data: { amount: balance.balance, description: 'e2e: empties the account before closing' },
        });
        expect(debit.ok(), `debit: ${debit.status()}`).toBe(true);
      }
      const closed = await request.post(`/accounts/${id}/close`, { headers: auth });
      expect(closed.ok(), `close: ${closed.status()}`).toBe(true);
    },
  };
}

/** The test admin of the project owner (infra/local/smoke.sh): the group claim makes the token an admin one. */
const userAdminToken = (request: APIRequestContext): Promise<string> =>
  userToken(request, '00000000-0000-7000-8000-000000000001', 'admin');

/** The owner: a signed-up customer with an open account, on "Início". */
async function signedUpOwner(page: Page): Promise<void> {
  await signUp(page, uniqueEmail());
  await completeProfile(page, 'Dono dos Contatos E2E', uniquePhoneDigits());
  await openAccount(page);
}

/** Sends R$ 1,00 to the phone, with the option of saving the contact when `saveAs` is given. */
async function sendOneReal(page: Page, counterpart: Counterpart, saveAs?: string): Promise<void> {
  await chooseRecipient(page, counterpart.phone, counterpart.name);
  await typeAmount(page, '1,00');
  await page.getByRole('button', { name: 'Continuar' }).click();
  await expect(page.getByRole('heading', { name: 'Confirme o envio' })).toBeVisible();
  if (saveAs !== undefined) {
    await page.getByRole('checkbox', { name: 'Salvar como contato' }).check();
    await page.getByLabel('Nome do contato').fill(saveAs);
  }
  await page.getByRole('button', { name: 'Confirmar', exact: true }).click();
  await expect(page.getByRole('status').filter({ hasText: 'Concluída' })).toBeVisible({
    timeout: 30_000,
  });
}

test('saves the recipient as a contact on the transfer and sends again from the contact', async ({
  page,
  request,
}) => {
  const counterpart = await createCounterpart(request, 'Ana Contato E2E');
  await signedUpOwner(page);

  await sendOneReal(page, counterpart, 'Ana da padaria');
  await expect(page.getByText('Contato salvo.')).toBeVisible();

  await page.getByRole('link', { name: 'Contatos', exact: true }).first().click();
  await expect(page.getByRole('heading', { name: 'Contatos', level: 1 })).toBeVisible();
  await expect(page.getByText('Ana da padaria')).toBeVisible();
  await expectNoRawIds(page);

  // The contact opens Transferir by its phone: the amount step already shows who receives.
  await page.getByRole('button', { name: 'Transferir para Ana da padaria' }).click();
  await expect(page.getByRole('heading', { name: 'Quanto você quer enviar?' })).toBeVisible();
  await expect(page.getByText(counterpart.name)).toBeVisible();
});

test('shows the person the owner sent money to as a suggestion, by name only, that cannot be saved', async ({
  page,
  request,
}) => {
  const counterpart = await createCounterpart(request, 'Bia Sugestao E2E');
  await signedUpOwner(page);
  await sendOneReal(page, counterpart);

  // Suggestions come from events: reload "Início" until the person shows up.
  await page.getByRole('link', { name: 'Início', exact: true }).first().click();
  const suggestion = page.getByRole('button', { name: `Transferir para ${counterpart.name}` });
  await eventually(page, () => expect(suggestion).toBeVisible({ timeout: 2_000 }));
  const text = await page.locator('body').innerText();
  expect(text).not.toContain(counterpart.phone);
  expect(text).not.toMatch(UUID);

  await suggestion.click();
  await expect(page.getByRole('heading', { name: 'Quanto você quer enviar?' })).toBeVisible();
  await expect(page.getByText(counterpart.name)).toBeVisible();
  await typeAmount(page, '1,00');
  await page.getByRole('button', { name: 'Continuar' }).click();
  await expect(page.getByRole('heading', { name: 'Confirme o envio' })).toBeVisible();
  // A suggestion never reveals a phone, so it can never become a contact.
  await expect(page.getByRole('checkbox', { name: 'Salvar como contato' })).toHaveCount(0);
  const confirmText = await page.locator('body').innerText();
  expect(confirmText).not.toContain(counterpart.phone);
});

test('a closed account leaves the contacts and the suggestions', async ({ page, request }) => {
  const counterpart = await createCounterpart(request, 'Caio Encerrado E2E');
  await signedUpOwner(page);
  await sendOneReal(page, counterpart, 'Caio encerrado');

  await page.getByRole('link', { name: 'Início', exact: true }).first().click();
  const suggestion = page.getByRole('button', { name: `Transferir para ${counterpart.name}` });
  await eventually(page, () => expect(suggestion).toBeVisible({ timeout: 2_000 }));

  await counterpart.close();

  // The contact and the suggestion disappear as the closing event is consumed. The absence only counts once the
  // list has loaded: while the skeleton (aria-busy) is up, there is nothing to find and the check passes for free.
  await eventually(page, async () => {
    await expect(page.locator('[aria-busy="true"]')).toHaveCount(0, { timeout: 2_000 });
    await expect(suggestion).toHaveCount(0, { timeout: 2_000 });
  });
  await page.getByRole('link', { name: 'Contatos', exact: true }).first().click();
  await expect(page.getByRole('heading', { name: 'Contatos', level: 1 })).toBeVisible();
  await eventually(page, async () => {
    await expect(page.locator('[aria-busy="true"]')).toHaveCount(0, { timeout: 2_000 });
    await expect(page.getByText('Caio encerrado')).toHaveCount(0, { timeout: 2_000 });
  });
});
