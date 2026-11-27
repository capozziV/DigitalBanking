# Checklist de migracao (Angular para React)

Uma linha por it(...) dos specs do Angular. Tasks 2-7 portaram os casos; a Task 8 consolidou as marcas (dos relatos das Tasks 4-7) e apaga este arquivo.

## src/app/app.routes.spec.ts

- [x] L17: 'redirects the old /avisos path to /notificacoes', async () => { -> src/routes.test.tsx: redirects the old /avisos to /notificacoes
- [x] L91: `shows the error screen on ${url} with ${endpoint} in 503, without a loop`, async () => { -> src/shell/guards.test.tsx: it.each /inicio, /entrar, /completar-cadastro with loadFailed go to /indisponivel (no loop: Indisponivel has no guard)
- [x] L108: 'opens the page that was asked when the retry works', async () => { -> src/pages/unavailable/UnavailablePage.test.tsx: returns to the page it came from, not the start, after a successful retry
- [x] L120: 'shows the error screen after a right sign-in with the profile failing', async () => { -> src/pages/complete-profile/CompleteProfilePage.test.tsx: leaves the registration when it worked and only the profile load failed; sign-in path: the guard decides on loadFailed (guards it.each)
- [x] L135: 'retries from the start when the error address itself was opened', async () => { -> src/pages/unavailable/UnavailablePage.test.tsx: goes to the start when there is no address to return to

## src/app/app.spec.ts

- [x] L6: 'hosts the router outlet', async () => { -> src/app.test.tsx: opens on Entrar for a visitor, with the capzzPay title (no router outlet in React; RouterProvider)

## src/app/core/auth.interceptor.spec.ts

- [x] L35: 'sends the CSRF header on non-GET requests', () => { -> src/lib/bff-client.test.ts: adds X-CSRF-Token from bank_csrf on POST
- [x] L42: 'does not send the CSRF header on GET', () => { -> src/lib/bff-client.test.ts: does not add it on GET
- [x] L49: 'does not send the CSRF header to other origins', () => { -> src/lib/bff-client.test.ts: does not add it outside /bff/
- [x] L56: 'clears the session and goes to Entrar on 401', () => { -> src/lib/bff-client.test.ts + session.test.ts: 401 outside /bff/auth notifies session lost once; 401 outside /bff/auth clears the session (redirect to /entrar is the guard in Task 3)
- [x] L66: 'lets a wrong password on sign in reach the screen', () => { -> src/lib/bff-client.test.ts: 401 on /bff/auth/sign-in does not

## src/app/core/guards.spec.ts

- [x] L38: `${name} sends a 503 of ${failing} to the error screen`, async () => { -> src/shell/guards.test.tsx: it.each of the three guards with loadFailed -> /indisponivel
- [x] L58: 'authGuard sends an anonymous visitor to Entrar', async () => { -> src/shell/guards.test.tsx: sends a visitor on a customer screen to Entrar
- [x] L64: 'authGuard lets an authenticated visitor through', async () => { -> src/shell/guards.test.tsx: lets a customer through to the screen (authenticated + customer)
- [x] L72: 'profileGuard sends a user without customer to Completar cadastro', async () => { -> src/shell/guards.test.tsx: sends a signed-in user without customer to Completar cadastro
- [x] L80: 'profileGuard lets a registered customer through', async () => { -> src/shell/guards.test.tsx: lets a customer through to the screen
- [x] L91: 'unregisteredGuard sends a registered customer to Início', async () => { -> src/shell/guards.test.tsx: sends a customer on Completar cadastro to Início
- [x] L102: 'unregisteredGuard lets a user without customer through', async () => { -> src/shell/guards.test.tsx: keeps Completar cadastro for signed-in users without customer
- [x] L110: 'unregisteredGuard sends an anonymous visitor to Entrar', async () => { -> src/shell/guards.test.tsx: sends a visitor on Completar cadastro to Entrar
- [x] L116: 'profileGuard sends an anonymous visitor to Entrar', async () => { -> src/shell/guards.test.tsx: sends a visitor on a customer screen to Entrar
- [x] L122: 'guestGuard sends an authenticated visitor into the app', async () => { -> src/shell/guards.test.tsx: sends a customer on Entrar or Criar conta into the app
- [x] L130: 'guestGuard lets an anonymous visitor see Entrar', async () => { -> src/shell/guards.test.tsx: lets a visitor see Entrar and Criar conta

## src/app/core/session.service.spec.ts

- [x] L23: 'loads an anonymous session', async () => { -> src/lib/session.test.ts: loads an anonymous session
- [x] L31: 'loads the profile when authenticated', async () => { -> src/lib/session.test.ts: loads the profile when authenticated
- [x] L43: 'treats a failed session call as anonymous', async () => { -> src/lib/session.test.ts: treats a failed session call as anonymous
- [x] L50: 'keeps the session when the BFF is unavailable (503)', async () => { -> src/lib/session.test.ts: keeps the session when the BFF is unavailable (503)
- [x] L63: 'clears the session when the BFF answers 401', async () => { -> src/lib/session.test.ts: clears the session when the BFF answers 401
- [x] L72: 'does not reload a loaded session', async () => { -> src/lib/session.test.ts: does not reload a loaded session
- [x] L80: 'signs in and then loads the session', async () => { -> src/lib/session.test.ts: signs in and then loads the session
- [x] L97: 'signs up and reports whether a code is required', async () => { -> src/lib/session.test.ts: signs up and reports whether a code is required
- [x] L103: 'confirms the sign up code', async () => { -> src/lib/session.test.ts: confirms the sign up code
- [x] L111: 'signs out, clears the state and goes to Entrar', async () => { -> src/lib/session.test.ts: signs out and clears the state (redirect to /entrar is Task 3)
- [x] L127: `does not declare the sign-out done when the POST fails with ${status}`, async () => { -> src/lib/session.test.ts: does not declare the sign-out done when the POST fails with %d
- [x] L143: 'counts a session that no longer exists (401) as signed out', async () => { -> src/lib/session.test.ts: counts a session that no longer exists (401) as signed out
- [x] L154: 'forgets a failed load when the session is cleared', () => { -> src/lib/session.test.ts: forgets a failed load when the session is cleared
- [x] L160: 'forgets a failed sign-out when the session is cleared', () => { -> src/lib/session.test.ts: forgets a failed sign-out when the session is cleared
- [x] L166: 'loads the unread count', async () => { -> src/lib/session.test.ts: loads the unread count
- [x] L173: 'keeps the last unread count when the call fails', async () => { -> src/lib/session.test.ts: keeps the last unread count when the call fails
- [x] L181: 'does not overlap unread calls', async () => { -> src/lib/session.test.ts: does not overlap unread calls
- [x] L189: 'does not let a count requested before marking as read overwrite the new one', async () => { -> src/lib/session.test.ts: does not let a count requested before marking as read overwrite the new one
- [x] L201: 'keeps one call in flight after a fresh read finishes behind a stale one', async () => { -> src/lib/session.test.ts: keeps one call in flight after a fresh read finishes behind a stale one
- [x] L214: 'ignores a count that arrives after clear and does not reuse that call for the next user', async () => { -> src/lib/session.test.ts: stale unread answer is discarded after clear
- [x] L248: 'refreshes every 30 seconds while the tab is visible', async () => { -> src/lib/session.test.ts: refreshes every 30 seconds while the tab is visible
- [x] L260: 'skips the tick while the tab is hidden', async () => { -> src/lib/session.test.ts: skips the tick while the tab is hidden
- [x] L267: 'refreshes right away when the tab becomes visible again', async () => { -> src/lib/session.test.ts: refreshes right away when the tab becomes visible again
- [x] L277: 'does not start a second timer when started twice', async () => { -> src/lib/session.test.ts: does not start a second timer when started twice
- [x] L284: 'stops when asked and when the session is cleared', async () => { -> src/lib/session.test.ts: stops when asked and when the session is cleared

## src/app/pages/account/account.component.spec.ts

- [x] L53: 'signs out from Minha conta', async () => { -> src/pages/account/AccountPage.test.tsx: signs out from Minha conta
- [x] L65: 'shows the customer and the account data', async () => { -> src/pages/account/AccountPage.test.tsx: shows the customer, the account data and the card of the account type
- [x] L74: 'changes the phone sending only digits and reloads the profile', async () => { -> src/pages/account/AccountPage.test.tsx: masks the phone while typing, sends only digits and reloads the profile
- [x] L91: 'blocks a phone that is not a mobile number', async () => { -> src/pages/account/AccountPage.test.tsx: blocks a phone that is not a mobile number
- [x] L99: 'shows the message when the phone is already used', async () => { -> src/pages/account/AccountPage.test.tsx: shows the message when the phone is already used
- [x] L111: 'asks for confirmation before closing the account', async () => { -> src/pages/account/AccountPage.test.tsx: close account asks for confirmation in a dialog, and cancel closes it without calling
- [x] L123: 'closes the account after the confirmation and reloads the profile', async () => { -> src/pages/account/AccountPage.test.tsx: closes the account after the confirmation and reloads the profile
- [x] L139: 'shows why the account could not be closed', async () => { -> src/pages/account/AccountPage.test.tsx: shows why the account could not be closed
- [x] L154: 'has no close button when there is no account', async () => { -> src/pages/account/AccountPage.test.tsx: has no close button when there is no account

## src/app/pages/complete-profile/complete-profile.component.spec.ts

- [x] L33: 'masks the phone while typing', async () => { -> src/pages/complete-profile/CompleteProfilePage.test.tsx: phone input masks while typing
- [x] L39: 'blocks the submit without a valid mobile phone', async () => { -> src/pages/complete-profile/CompleteProfilePage.test.tsx: blocks the submit without a valid mobile phone
- [x] L48: 'blocks the submit without a name', async () => { -> src/pages/complete-profile/CompleteProfilePage.test.tsx: blocks the submit without a name
- [x] L54: 'registers the customer and goes to the app', async () => { -> src/pages/complete-profile/CompleteProfilePage.test.tsx: registers the customer and goes to the app
- [x] L74: 'leaves the registration when it worked and only the profile load failed', async () => { -> src/pages/complete-profile/CompleteProfilePage.test.tsx: leaves the registration when it worked and only the profile load failed
- [x] L90: 'shows the BFF message when the customer already exists', async () => { -> src/pages/complete-profile/CompleteProfilePage.test.tsx: shows the BFF message when the customer already exists
- [x] L107: 'shows the problem detail when the phone is already used', async () => { -> src/pages/complete-profile/CompleteProfilePage.test.tsx: shows the problem detail when the phone is already used

## src/app/pages/home/home.component.spec.ts

- [x] L57: 'shows the balance card, the daily limit and the latest entries', async () => { -> src/pages/home/HomePage.test.tsx: shows the balance, the card of the account type, the daily limit and the latest entries
- [x] L78: 'fills the limit bar in proportion to what was used', async () => { -> src/pages/home/HomePage.test.tsx: fills the limit bar in proportion to what was used
- [x] L89: 'offers "Abrir conta" without calling /bff/home when the session has no account, and opens it', async () => { -> src/pages/home/HomePage.test.tsx: home shows "Abrir conta" when account is null, without calling /bff/home, and opens it
- [x] L118: 'falls back to "Abrir conta" when /bff/home answers 404', async () => { -> src/pages/home/HomePage.test.tsx: falls back to "Abrir conta" when /bff/home answers 404
- [x] L130: 'shows the message of a failed account opening', async () => { -> src/pages/home/HomePage.test.tsx: shows the message of a failed account opening
- [x] L147: 'shows a discreet notice with a retry when the load fails', async () => { -> src/pages/home/HomePage.test.tsx: shows a discreet notice with a retry when the load fails

## src/app/pages/notifications/notifications.component.spec.ts

- [x] L44: 'lists the notifications with the unread ones in bold', async () => { -> src/pages/notifications/NotificationsPage.test.tsx: lists the notifications with the unread ones marked and the counterpart name in the text
- [x] L60: 'marks everything as read up to the newest notification and refreshes the counter', async () => { -> src/pages/notifications/NotificationsPage.test.tsx: marks everything as read up to the newest notification and refreshes the counter
- [x] L89: 'does not let a count requested before marking as read bring the number back', async () => { -> store rule, src/lib/session.test.ts: does not let a count requested before marking as read overwrite the new one; the page asserts refreshUnread({ fresh: true })
- [x] L116: 'says so when there are no notifications', async () => { -> src/pages/notifications/NotificationsPage.test.tsx: shows the designed empty state when there are no notifications
- [x] L123: 'shows the retry notice when the load fails', async () => { -> src/pages/notifications/NotificationsPage.test.tsx: shows the retry notice when the load fails and tries again

## src/app/pages/sign-in/sign-in.component.spec.ts

- [x] L29: 'shows Entrar as the page heading with a link to Criar conta', () => { -> src/pages/sign-in/SignInPage.test.tsx: shows Entrar as the page heading with a link to Criar conta
- [x] L35: ['12345', '1234567', '12a456', ''])( -> src/pages/sign-in/SignInPage.test.tsx: blocks the submit for the password "%s" (12345, 12a456, empty); 1234567 -> caps the password field at six characters
- [x] L47: 'signs in with six digits and goes to the app', async () => { -> src/pages/sign-in/SignInPage.test.tsx: signs in with six digits and goes to the app
- [x] L64: 'shows the error when the credentials are wrong', async () => { -> src/pages/sign-in/SignInPage.test.tsx: wrong password shows the BFF message on the form and stays on /entrar

## src/app/pages/sign-up/sign-up.component.spec.ts

- [x] L46: [ -> src/pages/sign-up/SignUpPage.test.tsx: it.each of invalid passwords blocks the submit (1234567 cannot be typed: maxLength 6)
- [x] L57: 'blocks the submit when the confirmation differs', async () => { -> src/pages/sign-up/SignUpPage.test.tsx: blocks the submit when the confirmation differs
- [x] L65: 'asks for the e-mail code only when the BFF requires it', async () => { -> src/pages/sign-up/SignUpPage.test.tsx: asks for the e-mail code only when the BFF requires it
- [x] L87: 'skips the code and signs in when no confirmation is required', async () => { -> src/pages/sign-up/SignUpPage.test.tsx: skips the code and signs in when no confirmation is required
- [x] L96: 'shows the BFF message when the e-mail is already taken', async () => { -> src/pages/sign-up/SignUpPage.test.tsx: shows the BFF message when the e-mail is already taken
- [x] L111: 'accepts only a 6 digit e-mail code', async () => { -> src/pages/sign-up/SignUpPage.test.tsx: accepts only a 6 digit e-mail code
- [x] L127: 'shows the problem detail when the e-mail is already taken', async () => { -> src/pages/sign-up/SignUpPage.test.tsx: shows the problem detail when the e-mail is already taken

## src/app/pages/statement/statement.component.spec.ts

- [x] L43: 'shows "Bônus de boas-vindas" as an entry, with the down arrow', async () => { -> src/pages/statement/StatementPage.test.tsx: shows "Bônus de boas-vindas" as an entry, with the down arrow
- [x] L55: 'loads the next page by the cursor and hides the button on the last one', async () => { -> src/pages/statement/StatementPage.test.tsx: "Carregar mais" sends the cursor and appends, hiding the button on the last page
- [x] L72: 'says so when there are no entries', async () => { -> src/pages/statement/StatementPage.test.tsx: says so when there are no entries
- [x] L78: 'shows the retry notice when the load fails and tries again', async () => { -> src/pages/statement/StatementPage.test.tsx: shows the retry notice when the load fails and tries again

## src/app/pages/transfer/transfer-attempt.store.spec.ts

- [x] L13: 'says whether the key already existed', async () => { -> src/lib/transfer-attempt.test.ts: says whether the key already existed
- [x] L21: 'a late settle of an older attempt does not drop the key of a newer one', async () => { -> src/lib/transfer-attempt.test.ts: a late settle of an older attempt does not drop the key of a newer one

## src/app/pages/transfer/transfer.component.spec.ts

- [x] L115: 'starts at the phone step and blocks an invalid phone', async () => { -> src/pages/transfer/TransferPage.test.tsx: starts at the phone step and blocks an invalid phone
- [x] L124: 'shows the full name of the recipient to be checked, then asks the amount', async () => { -> src/pages/transfer/TransferPage.test.tsx: shows the full name of the recipient to be checked, then asks the amount
- [x] L132: 'confirms with the name and the amount before sending', async () => { -> src/pages/transfer/TransferPage.test.tsx: confirms with the name and the amount before sending
- [x] L140: 'refuses an amount that is not a positive value', async () => { -> no longer applies as written: the keypad cannot produce a non-positive amount; src/pages/transfer/AmountStep.test.tsx: keeps "Continuar" disabled while the amount is zero
- [x] L148: 'shows the BFF message when the phone has no account to receive', async () => { -> src/pages/transfer/TransferPage.test.tsx: shows the BFF message when the phone has no account to receive
- [x] L166: 'sends the amount in cents with the recipient token and an Idempotency-Key', async () => { -> src/pages/transfer/TransferPage.test.tsx: sends the amount in cents with the recipient token and an Idempotency-Key
- [x] L176: 'sends one POST on a double click on Confirmar', async () => { -> src/pages/transfer/TransferPage.test.tsx: two fast clicks send one POST with one Idempotency-Key
- [x] L189: 'keeps the same Idempotency-Key when the user retries after a failure', async () => { -> src/pages/transfer/TransferPage.test.tsx: keeps the same key when the user retries after a failure
- [x] L203: 'uses a new Idempotency-Key when the amount changes after going back', async () => { -> src/pages/transfer/TransferPage.test.tsx: uses a new key when the amount changes after going back
- [x] L218: 'keeps the Idempotency-Key when going back and confirming the same amount', async () => { -> src/pages/transfer/TransferPage.test.tsx: keeps the key when going back and confirming the same amount
- [x] L232: 'fetches the reason right away when the POST already answers a final status', async () => { -> src/pages/transfer/TransferPage.test.tsx: fetches the reason right away when the POST already answers a final status
- [x] L247: 'keeps the key when the recipient is looked up again and gets another token', async () => { -> src/pages/transfer/TransferPage.test.tsx: keeps the key when the recipient is looked up again and gets another token
- [x] L258: 'keeps the key when the recipient token expired after a lost answer', async () => { -> src/pages/transfer/TransferPage.test.tsx: keeps the key when the recipient token expired after a lost answer
- [x] L275: 'uses a new key for another recipient', async () => { -> src/pages/transfer/TransferPage.test.tsx: uses a new key for another recipient
- [x] L286: 'finds the first key again when the user comes back to the first amount', async () => { -> src/lib/transfer-attempt.test.ts (one key per intent, stored by intent) and src/pages/transfer/TransferPage.test.tsx: uses a new key when the amount changes after going back
- [x] L301: 'keeps the key when the user leaves the page after a lost answer and returns', async () => { -> src/pages/transfer/TransferPage.test.tsx: keeps the key when the user leaves the page after a lost answer and returns
- [x] L311: 'keeps the key when the tab reloads after a lost answer', async () => { -> src/pages/transfer/TransferPage.test.tsx: keeps the key when the user leaves the page after a lost answer and returns (a reload is the same remount with the same session storage)
- [x] L321: 'keeps the key when the same user signs in again', async () => { -> src/pages/transfer/TransferPage.test.tsx: never gives the key to another user of the tab, and keeps it for its owner (same owner -> same key)
- [x] L334: 'never gives the key to another user of the tab, and keeps it for its owner', async () => { -> src/lib/transfer-attempt.test.ts: never gives the key to another user of the tab, and keeps it for its owner (store rule; the screen still goes to Task 7)
- [x] L352: 'does not leave the e-mail or the phone readable in the tab storage', async () => { -> src/lib/transfer-attempt.test.ts: does not leave the e-mail or the phone readable in the tab storage
- [x] L361: 'keeps the key when the user leaves before the final status', async () => { -> src/pages/transfer/TransferPage.test.tsx: keeps the key when the user leaves before the final status
- [x] L373: 'keeps the key when the final answer arrives after the user left the page', async () => { -> src/pages/transfer/TransferPage.test.tsx: keeps the key when the final answer arrives after the user left the page
- [x] L387: 'keeps the key for "Nova transferência" while the status is still not final', async () => { -> src/pages/transfer/TransferPage.test.tsx: keeps the key for "Nova transferência" while the status is still not final
- [x] L404: `uses a new key for the same transfer after ${status} in the POST answer`, async () => { -> src/pages/transfer/TransferPage.test.tsx: settles the attempt: a new key for the same transfer after the POST answer (each final status)
- [x] L419: `uses a new key after leaving a transfer that polling showed ${status}`, async () => { -> src/pages/transfer/TransferPage.test.tsx: settles the attempt: a new key after polling showed it and the user left (each final status)
- [x] L441: 'warns when "Nova transferência" after "Ainda processando" sends the same transfer', async () => { -> src/pages/transfer/TransferPage.test.tsx: warns when "Nova transferência" after "Ainda processando" sends the same transfer
- [x] L462: 'warns when the user left with the POST in flight and sends the same transfer later', async () => { -> src/pages/transfer/TransferPage.test.tsx: resumes with the same key and shows the status (the resumed notice after leaving with the POST in flight)
- [x] L478: 'does not warn on the first transfer', async () => { -> src/pages/transfer/TransferPage.test.tsx: does not warn on the first transfer
- [x] L488: 'does not warn on an equal transfer after a final status was seen', async () => { -> src/pages/transfer/TransferPage.test.tsx: does not warn on an equal transfer after a final status was seen
- [x] L508: 'cannot go back until the POST ends, then can', async () => { -> src/pages/transfer/TransferPage.test.tsx: keeps Voltar disabled until the POST ends
- [x] L526: 'says the send could not be confirmed and that trying here is safe', async () => { -> src/pages/transfer/TransferPage.test.tsx: says the send could not be confirmed and that trying here is safe
- [x] L540: 'sends nothing when reading the storage throws', async () => { -> src/pages/transfer/TransferPage.test.tsx: sends nothing when reading the storage throws
- [x] L551: 'sends nothing when writing the storage throws', async () => { -> src/pages/transfer/TransferPage.test.tsx: sends nothing when writing the storage throws
- [x] L562: 'sends nothing when crypto.subtle is missing', async () => { -> src/pages/transfer/TransferPage.test.tsx: sends nothing when crypto.subtle is missing
- [x] L585: 'polls every second and shows the transfer as completed, then stops', async () => { -> src/pages/transfer/TransferPage.test.tsx: polls every second, shows the transfer as completed, then stops
- [x] L596: 'shows the reason of a refused transfer and stops polling', async () => { -> src/pages/transfer/TransferPage.test.tsx: shows the reason of a refused transfer and stops polling
- [x] L605: 'shows the reason of a returned (compensated) transfer', async () => { -> src/pages/transfer/TransferPage.test.tsx: shows the reason of a returned (compensated) transfer
- [x] L614: 'keeps polling after a failed poll', async () => { -> src/pages/transfer/TransferPage.test.tsx: keeps polling after a failed poll
- [x] L623: 'gives up after 30 s with "Ainda processando"', async () => { -> src/pages/transfer/TransferPage.test.tsx: gives up after 30 s with "Ainda processando"
- [x] L637: 'starts a new transfer with a new Idempotency-Key', async () => { -> src/pages/transfer/TransferPage.test.tsx: starts a new transfer with a new Idempotency-Key

## src/app/shared/amount.spec.ts

- [x] L4: [ -> src/lib/money.test.ts: reads %s as %d cents
- [x] L16: [ -> src/lib/money.test.ts: refuses %s
- [x] L32: 'never goes through floating point', () => { -> src/lib/money.test.ts: never goes through floating point

## src/app/shared/app-footer.component.spec.ts

- [x] L5: 'shows the copyright line', async () => { -> src/shell/AppShell.test.tsx: shows the footer (© 2026 capzz.labs)

## src/app/shared/entry-icon.component.spec.ts

- [x] L12: 'shows a filled circle with a down arrow for a credit', async () => { -> src/components/entries/EntryIcon.test.tsx: shows a filled circle with a down arrow for a credit
- [x] L20: 'shows a hollow circle with an up arrow for a debit', async () => { -> src/components/entries/EntryIcon.test.tsx: shows a hollow circle with an up arrow for a debit

## src/app/shared/entry-list.component.spec.ts

- [x] L30: 'shows the welcome bonus as an entry (down arrow, bold amount)', async () => { -> src/components/entries/EntryList.test.tsx: shows the welcome bonus as an entry (down arrow, bold amount)
- [x] L40: 'shows a debit as an exit (up arrow, grey amount)', async () => { -> src/components/entries/EntryList.test.tsx: shows a debit as an exit (up arrow, muted amount)
- [x] L49: 'falls back to the entry kind when the description is null', async () => { -> src/components/entries/EntryList.test.tsx: falls back to the entry kind when the description is null

## src/app/shared/money.pipe.spec.ts

- [x] L6: 'formats cents as reais with thousands separator', () => { -> src/lib/money.test.ts: formats cents as reais with thousands separator
- [x] L10: 'puts the sign before the currency symbol', () => { -> src/lib/money.test.ts: puts the sign before the currency symbol
- [x] L14: 'pads cents below one real', () => { -> src/lib/money.test.ts: pads cents below one real
- [x] L19: 'groups millions', () => { -> src/lib/money.test.ts: groups millions
- [x] L23: 'shows a dash for missing or fractional values', () => { -> src/lib/money.test.ts: shows a dash for missing or fractional values

## src/app/shared/password.spec.ts

- [x] L7: 'accepts exactly six digits', () => { -> src/lib/password.test.ts: accepts exactly six digits
- [x] L11: 'rejects five digits', () => { -> src/lib/password.test.ts: rejects five digits
- [x] L15: 'rejects seven digits', () => { -> src/lib/password.test.ts: rejects seven digits
- [x] L19: 'rejects letters', () => { -> src/lib/password.test.ts: rejects letters
- [x] L23: 'rejects empty', () => { -> src/lib/password.test.ts: rejects empty
- [x] L35: 'passes when equal', () => { -> src/lib/password.test.ts: passes when equal
- [x] L39: 'fails when different', () => { -> src/lib/password.test.ts: fails when different

## src/app/shared/phone.spec.ts

- [x] L5: 'masks progressively', () => { -> src/lib/phone.test.ts: masks progressively
- [x] L13: 'ignores non digits and extra digits', () => { -> src/lib/phone.test.ts: ignores non digits and extra digits
- [x] L18: 'validates a Brazilian mobile number', () => { -> src/lib/phone.test.ts: validates a Brazilian mobile number

## src/app/shell/app-shell.component.spec.ts

- [x] L53: 'shows the footer', async () => { -> src/shell/AppShell.test.tsx: shows the footer
- [x] L58: 'shows a discreet notice with a retry button only when the session load failed', async () => { -> moved: the session load failure is a full screen now (guards -> /indisponivel, UnavailablePage.test.tsx "Tentar de novo"), not a notice inside the shell
- [x] L70: 'lists the five menu items', async () => { -> src/shell/AppShell.test.tsx: it.each Principal / Abas lists the five destinations
- [x] L79: 'shows the unread counter next to Notificações', async () => { -> src/shell/AppShell.test.tsx: shows the unread count on the bell (the count lives on the bell now, not next to a menu item)
- [x] L84: 'shows one bell: at the top of the content when wide, in the top bar when narrow', async () => { -> src/shell/AppShell.test.tsx: one bell per navigation (side nav from 1024 px, top bar below); the CSS breakpoint is checked in the browser (390 and 1280 px, task 8 audit)
- [x] L94: 'polls the unread counter while mounted and stops when destroyed', async () => { -> src/shell/AppShell.test.tsx: polls the unread count while mounted
- [x] L102: 'starts the unread polling on init', async () => { -> src/shell/AppShell.test.tsx: reads the unread count right away, then polls it
- [x] L108: 'uses the 960 px breakpoint', async () => { -> no longer applies: the 960 px hamburger menu was replaced by the tab bar below 1024 px and the side nav from 1024 px (spec "Direção visual")
- [x] L113: 'keeps the menu fixed and hides the hamburger at 960 px or wider', async () => { -> no longer applies: no hamburger; side nav from 1024 px (lg), checked in the browser at 1280 px
- [x] L119: 'collapses the menu below 960 px and opens it with the hamburger', async () => { -> no longer applies: no collapsed menu; the tab bar is always visible below 1024 px
- [x] L132: 'moves the focus to the first item when the menu opens and back to the hamburger on Escape', async () => { -> no longer applies: no menu to open; the tab bar and side nav are plain links in the tab order
- [x] L149: 'reads the unread counter to screen readers as text', async () => { -> src/shell/AppShell.test.tsx: shows the unread count on the bell + src/shell/NotificationBell.test.tsx: shows the unread counter on the bell, as text for screen readers too
- [x] L156: 'closes the collapsed menu after choosing an item', async () => { -> no longer applies: no collapsed menu to close
- [x] L165: 'shows Sair as a visible menu item with an icon, below 960 px too', async () => { -> src/shell/AppShell.test.tsx: signs out from the side navigation; below 1024 px Sair is on Minha conta (AccountPage.test.tsx: signs out from Minha conta)
- [x] L176: 'signs out from the menu: calls the BFF, clears the session and goes to Entrar', async () => { -> src/shell/AppShell.test.tsx: signs out from the side navigation + src/lib/session.test.ts: signs out and clears the state; the guard sends to /entrar (guards.test.tsx)
- [x] L190: 'says that the sign-out failed and leaves only after a retry works', async () => { -> src/shell/AppShell.test.tsx: warns when the sign-out was not confirmed and lets the user try again

## src/app/shell/notification-bell.component.spec.ts

- [x] L58: 'shows the unread counter on the bell, as text for screen readers too', async () => { -> src/shell/NotificationBell.test.tsx: shows the unread counter on the bell, as text for screen readers too
- [x] L67: 'opens a panel with the notifications and marks them read up to the newest', async () => { -> src/shell/NotificationBell.test.tsx: opens a panel with the notifications and marks them read up to the newest
- [x] L87: 'does not let a count requested before marking as read bring the number back', async () => { -> store rule, src/lib/session.test.ts: does not let a count requested before marking as read overwrite the new one
- [x] L101: 'does not mark anything when everything is already read', async () => { -> src/shell/NotificationBell.test.tsx: does not mark anything when everything is already read
- [x] L107: 'says so when there are no notifications', async () => { -> src/shell/NotificationBell.test.tsx: says so when there are no notifications
- [x] L114: 'fetches the next page by the cursor when the list is scrolled to the end', async () => { -> src/shell/NotificationBell.test.tsx: fetches the next page by the cursor when the list is scrolled to the end
- [x] L131: 'does not fetch more before the end of the list', async () => { -> src/shell/NotificationBell.test.tsx: does not fetch more before the end of the list
- [x] L142: 'shows the retry notice when the load fails and tries again', async () => { -> src/shell/NotificationBell.test.tsx: shows the retry notice when the load fails and tries again
- [x] L154: 'closes with Escape and returns the focus to the bell', async () => { -> src/shell/NotificationBell.test.tsx: closes with Escape and returns the focus to the bell
- [x] L165: 'closes on a click outside, but not on a click inside', async () => { -> src/shell/NotificationBell.test.tsx: closes when the bell is clicked again and on a click outside (task 8; a click inside keeps it: the scroll and retry tests click inside)
- [x] L178: 'closes when the bell is clicked again', async () => { -> src/shell/NotificationBell.test.tsx: closes when the bell is clicked again and on a click outside (task 8)
- [x] L186: 'closes on navigation', async () => { -> src/shell/NotificationBell.test.tsx: closes on any route change, not only through its own link (task 8)
- [x] L194: 'reloads from the first page every time it opens', async () => { -> src/shell/NotificationBell.test.tsx: reloads from the first page every time it opens
