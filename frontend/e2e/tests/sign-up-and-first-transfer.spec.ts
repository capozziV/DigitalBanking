import { expect, test } from '@playwright/test';
import {
  completeProfile,
  DEMO,
  DEMO_PHONE_DIGITS,
  eventually,
  expectNoRawIds,
  expectSettledBalance,
  openAccount,
  signUp,
  transfer,
  uniqueEmail,
  uniquePhoneDigits,
} from './support';

test('a new customer signs up, opens the account, sees the bonus and sends the first transfer', async ({
  page,
}) => {
  await signUp(page, uniqueEmail());
  await completeProfile(page, 'Cliente Novo E2E', uniquePhoneDigits());

  // Waits for the balance to count up, with the welcome bonus as the only entry.
  await openAccount(page);
  await expect(page.getByText(/· saldo R\$\s100,00 ·/)).toBeVisible();
  // The statement is projected from events: it may take a moment to show the bonus.
  await page.getByRole('link', { name: 'Extrato', exact: true }).first().click();
  await eventually(page, () =>
    expect(page.getByText('Bônus de boas-vindas')).toBeVisible({ timeout: 2_000 }),
  );

  // Step 2 shows the recipient's full name before anything is sent.
  await transfer(page, DEMO_PHONE_DIGITS, '10,00', DEMO.fullName);
  await expect(page.getByRole('status')).toContainText('Concluída', { timeout: 30_000 });
  await expect(page.getByRole('heading', { name: 'Transferência concluída' })).toBeVisible();

  await page.getByRole('link', { name: 'Extrato', exact: true }).first().click();
  await eventually(page, () =>
    expect(page.getByText(/−\s*R\$\s*10,00/)).toBeVisible({ timeout: 2_000 }),
  );
  // The description comes from the transfers service in English with the counterpart's account id: the BFF translates it.
  await expect(page.getByText('Transferência enviada').first()).toBeVisible();
  await expectNoRawIds(page);
  await page.getByRole('link', { name: 'Início', exact: true }).first().click();
  await expect(page.getByText('Saldo disponível')).toBeVisible();
  // R$ 100,00 of the bonus minus the R$ 10,00 sent, once the count-up settles.
  await expect(page.getByText(/· saldo R\$\s90,00 ·/)).toBeVisible();
  await expectSettledBalance(page);
  await expectNoRawIds(page);
  await page.getByRole('link', { name: 'Extrato', exact: true }).first().click();
  await page
    .getByRole('link', { name: /^Notificações/ })
    .first()
    .click();
  await eventually(page, () =>
    expect(page.getByText('Transferência enviada')).toBeVisible({ timeout: 2_000 }),
  );
});
