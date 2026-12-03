import { expect, test } from '@playwright/test';
import {
  chooseRecipient,
  clearAmount,
  completeProfile,
  DEMO,
  DEMO_PHONE_DIGITS,
  openAccount,
  signUp,
  typeAmount,
  uniqueEmail,
  uniquePhoneDigits,
} from './support';

// Despite the file name (kept: the spec of stage 11 lists the five scenarios by it), the daily limit is
// proved only on the keypad, before sending. The refusal by the saga is for insufficient balance: a new
// account has R$ 100,00, so it cannot reach R$ 5.000,00 in one day; a refusal by the limit itself is
// covered by the transfers service tests.
// A fresh customer, not the demo: parallel specs never share the demo's own daily limit (R$ 5.000,00).
test('an amount above the daily limit is held on the keypad and a transfer refused for balance says why in Portuguese', async ({
  page,
}) => {
  await signUp(page, uniqueEmail());
  await completeProfile(page, 'Cliente Limite E2E', uniquePhoneDigits());
  await openAccount(page);

  // The keypad reads what is left of today's limit and does not let more than that go on.
  await chooseRecipient(page, DEMO_PHONE_DIGITS, DEMO.fullName);
  await expect(page.getByText(/^Disponível hoje: R\$\s5\.000,00 de R\$\s5\.000,00$/)).toBeVisible();
  await typeAmount(page, '5.000,01');
  await expect(page.getByText(/acima do que resta no limite de hoje/)).toBeVisible();
  await expect(page.getByRole('button', { name: 'Continuar' })).toBeDisabled();

  // Within the limit but above the balance of a new account: the saga refuses it and the reason is in Portuguese.
  await clearAmount(page);
  await typeAmount(page, '4.000,00');
  await page.getByRole('button', { name: 'Continuar' }).click();
  await page.getByRole('button', { name: 'Confirmar', exact: true }).click();
  const status = page.getByRole('status');
  await expect(status).toContainText('Recusada', { timeout: 30_000 });
  await expect(page.getByText('Motivo: Saldo insuficiente para esta transferência.')).toBeVisible();
});
