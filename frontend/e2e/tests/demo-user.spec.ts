import { expect, test } from '@playwright/test';
import { DEMO, eventually, expectSettledBalance, signIn } from './support';

test('the demo user signs in and sees balance, statement entries and notifications', async ({
  page,
}) => {
  await signIn(page, DEMO.email, DEMO.password);

  await expect(page.getByText(`Olá, ${DEMO.fullName.split(' ')[0]}`)).toBeVisible();
  // The home crosses three services behind the BFF: allow for a cold stack.
  await expect(page.getByText('Saldo disponível')).toBeVisible({ timeout: 15_000 });
  await expectSettledBalance(page);

  await page.getByRole('link', { name: 'Extrato', exact: true }).first().click();
  await eventually(page, async () => {
    await expect(page.getByText('Bônus de boas-vindas')).toBeVisible({ timeout: 2_000 });
    await expect(page.getByRole('main').getByRole('listitem').nth(1)).toBeVisible({
      timeout: 2_000,
    });
  });

  await page
    .getByRole('link', { name: /^Notificações/ })
    .first()
    .click();
  await eventually(page, async () => {
    await expect(page.getByText('Transferência enviada').first()).toBeVisible({ timeout: 2_000 });
    await expect(page.getByText('Você recebeu uma transferência').first()).toBeVisible({
      timeout: 2_000,
    });
  });

  // No notification text may carry an account id.
  const texts = await page.getByRole('main').getByRole('listitem').allTextContents();
  expect(texts.length).toBeGreaterThan(0);
  for (const text of texts) {
    expect(text).not.toMatch(/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/i);
  }

  await page.getByRole('complementary').getByRole('button', { name: 'Sair' }).click();
  await expect(page).toHaveURL(/\/entrar$/);
  await page.goto('/inicio');
  await expect(page).toHaveURL(/\/entrar$/);
  await page.goBack();
  await expect(page).toHaveURL(/\/entrar$/);
});
