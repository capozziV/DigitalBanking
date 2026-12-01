import { expect, type Page } from '@playwright/test';

/** Demo user created by infra/local/seed.sh (DEMO_EMAIL, DEMO_PASSWORD and DEMO_PHONE of infra/local/.env.example). */
export const DEMO = {
  email: process.env['DEMO_EMAIL'] ?? 'demo@example.test',
  password: process.env['DEMO_PASSWORD'] ?? '123456',
  phone: process.env['DEMO_PHONE'] ?? '+5511999990001',
  fullName: 'Demo capzzPay',
};

/** The demo phone as typed in the masked field: DDD and number, without +55. */
export const DEMO_PHONE_DIGITS = DEMO.phone.replace(/^\+55/, '');

const unique = () => `${Date.now().toString(36)}${Math.random().toString(36).slice(2, 8)}`;

/** A new e-mail per call, so parallel specs and repeated runs never collide. */
export function uniqueEmail(): string {
  return `e2e-${unique()}@example.test`;
}

/**
 * A new Brazilian mobile number per call, as the 11 digits the form masks: DDD 11, a 9, then 8 random digits. The first
 * of the 8 is never 9, so it cannot hit the seed numbers (+55 11 9999-9000x).
 */
export function uniquePhoneDigits(): string {
  const first = 1 + Math.floor(Math.random() * 8);
  const rest = Math.floor(Math.random() * 10_000_000)
    .toString()
    .padStart(7, '0');
  return `119${first}${rest}`;
}

/** Creates the account on "Criar conta" (local identity needs no e-mail code) and lands on "Completar cadastro". */
export async function signUp(page: Page, email: string, password = '246810'): Promise<void> {
  await page.goto('/criar-conta');
  await page.getByLabel('E-mail').fill(email);
  await page.getByLabel('Senha (6 dígitos)').fill(password);
  await page.getByLabel('Confirme a senha').fill(password);
  await page.getByRole('button', { name: 'Continuar' }).click();
  await expect(page).toHaveURL(/\/completar-cadastro$/);
}

/** Fills "Completar cadastro" and lands on "Início". */
export async function completeProfile(
  page: Page,
  name: string,
  phoneDigits: string,
): Promise<void> {
  await page.getByLabel('Nome completo').fill(name);
  await page.getByLabel('Celular').fill(phoneDigits);
  await page.getByRole('button', { name: 'Concluir' }).click();
  await expect(page).toHaveURL(/\/inicio$/);
}

export async function signIn(page: Page, email: string, password: string): Promise<void> {
  await page.goto('/entrar');
  await page.getByLabel('E-mail').fill(email);
  await page.getByLabel('Senha (6 dígitos)').fill(password);
  await page.getByRole('button', { name: 'Entrar' }).click();
  await expect(page).toHaveURL(/\/inicio$/);
}

/** Opens the account on "Início" and waits for the balance to finish counting up. */
export async function openAccount(page: Page): Promise<void> {
  await page.getByRole('button', { name: 'Abrir conta' }).click();
  // Opening the account and loading the home cross three services: allow for a cold stack.
  await expect(page.getByText('Saldo disponível')).toBeVisible({ timeout: 15_000 });
  await expectSettledBalance(page);
}

const BRL = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
const AMOUNT = /-?R\$\s[\d.]+,\d{2}/g;

/** "-R$ 1.234,56" as integer cents, from the text only. */
function centsOf(text: string): number {
  const digits = text.replace(/\D/g, '');
  return (text.startsWith('-') ? -1 : 1) * Number.parseInt(digits, 10);
}

function formatCents(cents: number): string {
  const absolute = Math.abs(cents);
  const decimal = `${cents < 0 ? '-' : ''}${Math.floor(absolute / 100)}.${String(absolute % 100).padStart(2, '0')}`;
  return BRL.format(decimal as `${number}`);
}

/**
 * The available balance on "Início" counts up from zero. Waits for its final value: the balance plus the overdraft
 * limit, both read from the line under it (which does not animate).
 */
export async function expectSettledBalance(page: Page): Promise<void> {
  const detail = await page.getByText(/· saldo .* · cheque especial /).innerText();
  const [balanceText, overdraftText] = detail.match(AMOUNT) ?? [];
  expect(balanceText && overdraftText, `amounts in "${detail}"`).toBeTruthy();
  const available = centsOf(balanceText!) + centsOf(overdraftText!);
  await expect(page.getByTestId('balance')).toHaveText(formatCents(available));
}

/**
 * Statement and notices are projected from events, so they may lag the screen that caused them: reloads the page until
 * the check passes.
 */
export async function eventually(page: Page, check: () => Promise<void>): Promise<void> {
  let attempts = 0;
  await expect(async () => {
    // The first attempt looks at the page as it is; a reload before it would cut a pending navigation short.
    if (attempts++ > 0) await page.reload();
    await check();
  }).toPass({ timeout: 15_000, intervals: [500, 1_000, 2_000, 5_000] });
}

/** Goes to "Transferir", looks the recipient up by phone and checks the full name shown. */
export async function chooseRecipient(
  page: Page,
  phone: string,
  expectedRecipient: string,
): Promise<void> {
  await page.getByRole('link', { name: 'Transferir', exact: true }).first().click();
  await page.getByLabel('Celular do destinatário').fill(phone);
  await page.getByRole('button', { name: 'Próximo' }).click();
  await expect(page.getByText(expectedRecipient)).toBeVisible();
}

/**
 * Types an amount such as "5.000,01" on the keypad of the amount step, one digit button at a time (the keypad fills
 * the cents from the right), and checks the amount shown.
 */
export async function typeAmount(page: Page, amount: string): Promise<void> {
  for (const digit of amount.replace(/\D/g, '').replace(/^0+/, '')) {
    await page.getByRole('button', { name: digit, exact: true }).click();
  }
  await expect(page.getByRole('status', { name: 'Valor' })).toHaveText(
    new RegExp(`^R\\$\\s${amount.replace('.', '\\.')}$`),
  );
}

/** Erases the amount on the keypad back to zero. */
export async function clearAmount(page: Page): Promise<void> {
  const amount = page.getByRole('status', { name: 'Valor' });
  const erase = page.getByRole('button', { name: 'Apagar' });
  await expect(async () => {
    await erase.click();
    await expect(amount).toHaveText(/^R\$\s0,00$/, { timeout: 200 });
  }).toPass({ timeout: 10_000, intervals: [0] });
}

/** Runs the three steps of "Transferir" (recipient, amount, confirm); the caller asserts the result. */
export async function transfer(
  page: Page,
  phone: string,
  amount: string,
  expectedRecipient: string,
): Promise<void> {
  await chooseRecipient(page, phone, expectedRecipient);
  await typeAmount(page, amount);
  await page.getByRole('button', { name: 'Continuar' }).click();
  await expect(page.getByRole('heading', { name: 'Confirme o envio' })).toBeVisible();
  await page.getByRole('button', { name: 'Confirmar', exact: true }).click();
}

const UUID = /[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/i;
const RAW_TRANSFER_DESCRIPTION = /Transfer (to|from)\b|compensation/i;

/** The screen must not leak the other account's id or the raw English transfer description (customer-facing text is Portuguese). */
export async function expectNoRawIds(page: Page): Promise<void> {
  const text = await page.locator('body').innerText();
  expect(text).not.toMatch(UUID);
  expect(text).not.toMatch(RAW_TRANSFER_DESCRIPTION);
}
