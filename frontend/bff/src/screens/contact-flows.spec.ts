import { IDS, URLS, serviceProblem } from '../testing/bodies.js';
import { createTestApp, type SignedIn, type TestApp } from '../testing/test-app.js';

const { customer, transfers, accounts, statement } = URLS;
const CONTACTS = `${customer}/customers/me/contacts`;
const SUGGESTIONS = `${customer}/customers/me/suggestions`;
const PHONE_URL = `${customer}/customers/lookup?phone=${encodeURIComponent('+5521912345678')}`;
const RECIPIENT_URL = `${accounts}/accounts/recipient?customerId=${IDS.otherCustomer}`;
const KEY = 'a3f2c1de-0000-4000-8000-000000000001';

const account = {
  id: IDS.account,
  customerId: IDS.customer,
  type: 'FREE',
  status: 'ACTIVE',
  balance: 10000,
  overdraftLimit: 0,
  availableBalance: 10000,
};
const contactDto = {
  id: IDS.contact,
  recipientCustomerId: IDS.otherCustomer,
  name: 'Bruninho',
  recipientName: 'Bruno Lima',
  phone: '+5521912345678',
};

describe('contacts in the screens', () => {
  let t: TestApp;
  let user: SignedIn;

  beforeEach(async () => {
    t = await createTestApp();
    user = await t.signIn();
    t.backend
      .on('GET', `${customer}/customers/me`, {
        body: {
          id: IDS.customer,
          name: 'Ana Souza',
          email: 'ana@example.test',
          phone: '+5511987654321',
        },
      })
      .on('GET', `${accounts}/accounts/me`, { body: account })
      .on('GET', PHONE_URL, { body: { customerId: IDS.otherCustomer, fullName: 'Bruno Lima' } })
      .on('GET', RECIPIENT_URL, { body: { accountId: IDS.otherAccount } })
      .on('GET', CONTACTS, { body: [] })
      .on('GET', `${transfers}/accounts/${IDS.account}/daily-limit`, {
        body: { limitCents: 500000, usedCents: 0, availableCents: 500000 },
      })
      .on('GET', `${statement}/accounts/${IDS.account}/statement`, {
        body: { accountId: IDS.account, entries: [], nextCursor: null },
      });
  });
  afterEach(() => t.close());

  describe('GET /bff/home suggestions', () => {
    const suggestions = [
      { customerId: IDS.otherCustomer, name: 'Bruno Lima', isContact: true },
      { customerId: '88888888-8888-4888-8888-888888888888', name: 'Carla Dias', isContact: false },
    ];

    it('keeps the intentRef across loads while the ref changes, and tells recipients apart', async () => {
      t.backend.on('GET', SUGGESTIONS, { body: suggestions });
      const first = (await user.get('/bff/home').expect(200)).body.suggestions;
      const second = (await user.get('/bff/home').expect(200)).body.suggestions;
      expect(second[0].ref).not.toBe(first[0].ref);
      expect(second[0].intentRef).toBe(first[0].intentRef);
      expect(first[0].intentRef).not.toBe(first[1].intentRef);
      expect(first[0].intentRef).not.toContain(IDS.otherCustomer);
    });

    it('brings an opaque ref, the name and isContact, with no id and no phone', async () => {
      t.backend.on('GET', SUGGESTIONS, { body: suggestions });
      const response = await user.get('/bff/home').expect(200);
      expect(response.body.suggestions).toHaveLength(2);
      expect(response.body.suggestions[0]).toEqual({
        ref: expect.any(String),
        intentRef: expect.any(String),
        name: 'Bruno Lima',
        isContact: true,
      });
      expect(response.body.suggestions[0].ref).not.toBe(response.body.suggestions[1].ref);
      expect(response.text).not.toContain(IDS.otherCustomer);
      expect(response.text).not.toContain('8888');
      expect(response.text).not.toContain('phone');
    });

    it('answers an empty list when the customer service fails', async () => {
      t.backend.on('GET', SUGGESTIONS, { status: 500, body: { title: 'boom' } });
      const response = await user.get('/bff/home').expect(200);
      expect(response.body.suggestions).toEqual([]);
      expect(response.body.account.status).toBe('ACTIVE');
    });

    it('answers an empty list when the customer service is unreachable', async () => {
      t.backend.on('GET', SUGGESTIONS, () => {
        throw new TypeError('fetch failed');
      });
      const response = await user.get('/bff/home').expect(200);
      expect(response.body.suggestions).toEqual([]);
    });
  });

  describe('GET /bff/transfers/recipient?suggestion=', () => {
    async function refOf(): Promise<string> {
      t.backend.on('GET', SUGGESTIONS, {
        body: [{ customerId: IDS.otherCustomer, name: 'Bruno Lima', isContact: false }],
      });
      const home = await user.get('/bff/home').expect(200);
      return home.body.suggestions[0].ref as string;
    }

    it('resolves the ref to the recipient token, like the phone lookup', async () => {
      const ref = await refOf();
      const response = await user
        .get('/bff/transfers/recipient')
        .query({ suggestion: ref })
        .expect(200);
      expect(response.body).toEqual({
        recipientName: 'Bruno Lima',
        recipientToken: expect.any(String),
        isContact: false,
        canSaveContact: false,
      });
      expect(t.backend.callsTo('GET', RECIPIENT_URL)).toHaveLength(1);
      expect(t.backend.calls.some((c) => c.url.includes('/customers/lookup'))).toBe(false);
    });

    it('issues a token that creates the transfer to the account of the suggestion', async () => {
      const ref = await refOf();
      t.backend.on('POST', `${transfers}/transfers`, (call) => ({
        status: 201,
        body: {
          id: IDS.transfer,
          ...(call.body as object),
          status: 'PENDING',
          failureReason: null,
        },
      }));
      const found = await user.get('/bff/transfers/recipient').query({ suggestion: ref });
      await user
        .post('/bff/transfers')
        .set('Idempotency-Key', KEY)
        .send({ recipientToken: found.body.recipientToken, amount: 100 })
        .expect(201);
      expect(t.backend.callsTo('POST', `${transfers}/transfers`)[0]!.body).toMatchObject({
        destinationAccountId: IDS.otherAccount,
      });
    });

    it('answers isContact true when the person is already a contact', async () => {
      const ref = await refOf();
      t.backend.on('GET', CONTACTS, { body: [contactDto] });
      const response = await user
        .get('/bff/transfers/recipient')
        .query({ suggestion: ref })
        .expect(200);
      expect(response.body.isContact).toBe(true);
    });

    it.each([['not-issued'], [''], ['x'.repeat(500)]])(
      'answers 400 invalid_suggestion for %j',
      async (ref) => {
        const response = await user
          .get('/bff/transfers/recipient')
          .query({ suggestion: ref })
          .expect(400);
        expect(response.body.code).toBe('invalid_suggestion');
        expect(t.backend.calls.some((c) => c.url.includes('/accounts/recipient'))).toBe(false);
      },
    );

    it('answers 400 invalid_suggestion for a ref issued to another session', async () => {
      const ref = await refOf();
      for (const key of t.store.keys().filter((k) => k.startsWith('bff:suggestion:'))) {
        const raw = JSON.parse((await t.store.get(key))!) as Record<string, unknown>;
        await t.store.set(key, JSON.stringify({ ...raw, sessionId: 'another-session' }), 600);
      }
      const response = await user
        .get('/bff/transfers/recipient')
        .query({ suggestion: ref })
        .expect(400);
      expect(response.body.code).toBe('invalid_suggestion');
    });

    it('answers recipient_without_account when the person has no open account any more', async () => {
      const ref = await refOf();
      t.backend.on('GET', RECIPIENT_URL, serviceProblem(404, 'account-not-found', 'x', 'x', '/x'));
      const response = await user
        .get('/bff/transfers/recipient')
        .query({ suggestion: ref })
        .expect(404);
      expect(response.body.code).toBe('recipient_without_account');
    });
  });

  describe('saving a contact from a suggestion', () => {
    async function suggestionToken(): Promise<string> {
      t.backend.on('GET', SUGGESTIONS, {
        body: [{ customerId: IDS.otherCustomer, name: 'Bruno Lima', isContact: false }],
      });
      const home = await user.get('/bff/home').expect(200);
      const found = await user
        .get('/bff/transfers/recipient')
        .query({ suggestion: home.body.suggestions[0].ref });
      return found.body.recipientToken as string;
    }

    it('refuses saveContact with 400 contact_not_allowed, creates no transfer and never calls the customer to save', async () => {
      const recipientToken = await suggestionToken();
      const response = await user
        .post('/bff/transfers')
        .set('Idempotency-Key', KEY)
        .send({ recipientToken, amount: 1, saveContact: { name: 'Bruninho' } })
        .expect(400);
      expect(response.body).toEqual({
        code: 'contact_not_allowed',
        message: 'Para salvar como contato, busque a pessoa pelo telefone.',
      });
      expect(t.backend.callsTo('POST', `${transfers}/transfers`)).toHaveLength(0);
      expect(t.backend.callsTo('POST', CONTACTS)).toHaveLength(0);
    });

    it('treats saveContact false as absent: the transfer goes on', async () => {
      t.backend.on('POST', `${transfers}/transfers`, {
        status: 201,
        body: { id: IDS.transfer, status: 'PENDING', failureReason: null },
      });
      const recipientToken = await suggestionToken();
      const response = await user
        .post('/bff/transfers')
        .set('Idempotency-Key', KEY)
        .send({ recipientToken, amount: 1, saveContact: false })
        .expect(201);
      expect(response.body).toEqual({ id: IDS.transfer, status: 'PENDING' });
    });

    it('answers canSaveContact true only for the phone lookup of a person who is not a contact', async () => {
      const byPhone = await user.get('/bff/transfers/recipient').query({ phone: '21912345678' });
      expect(byPhone.body.canSaveContact).toBe(true);
      t.backend.on('GET', CONTACTS, { body: [contactDto] });
      const known = await user.get('/bff/transfers/recipient').query({ phone: '21912345678' });
      expect(known.body.canSaveContact).toBe(false);
    });

    it('requires the CSRF header on PATCH and DELETE of contacts', async () => {
      const request = (await import('supertest')).default;
      const login = await request(t.app.getHttpServer())
        .post('/bff/auth/sign-in')
        .send({ email: 'ana@example.test', password: '123456' });
      const cookies = (login.headers['set-cookie'] as unknown as string[])
        .map((c) => c.split(';')[0]!)
        .join('; ');
      const path = `/bff/contacts/${IDS.contact}`;
      await request(t.app.getHttpServer())
        .patch(path)
        .set('Cookie', cookies)
        .send({ name: 'x' })
        .expect(403);
      await request(t.app.getHttpServer()).delete(path).set('Cookie', cookies).expect(403);
      expect(t.backend.calls.some((c) => c.url.includes('/contacts/'))).toBe(false);
    });
  });

  describe('GET /bff/transfers/recipient?phone= isContact', () => {
    it('is false when the person is not a contact', async () => {
      const response = await user
        .get('/bff/transfers/recipient')
        .query({ phone: '21912345678' })
        .expect(200);
      expect(response.body.isContact).toBe(false);
    });

    it('is true when the person is a contact', async () => {
      t.backend.on('GET', CONTACTS, { body: [contactDto] });
      const response = await user
        .get('/bff/transfers/recipient')
        .query({ phone: '21912345678' })
        .expect(200);
      expect(response.body.isContact).toBe(true);
    });

    it('is false, and the lookup still works, when the contacts cannot be read', async () => {
      t.backend.on('GET', CONTACTS, { status: 500, body: { title: 'boom' } });
      const response = await user
        .get('/bff/transfers/recipient')
        .query({ phone: '21912345678' })
        .expect(200);
      expect(response.body.isContact).toBe(false);
      expect(typeof response.body.recipientToken).toBe('string');
    });

    it('asks for neither phone nor suggestion: 400 invalid_phone', async () => {
      const response = await user.get('/bff/transfers/recipient').expect(400);
      expect(response.body.code).toBe('invalid_phone');
    });
  });

  describe('POST /bff/transfers with saveContact', () => {
    async function token(): Promise<string> {
      const found = await user.get('/bff/transfers/recipient').query({ phone: '21912345678' });
      return found.body.recipientToken as string;
    }

    beforeEach(() => {
      t.backend.on('POST', `${transfers}/transfers`, (call) => ({
        status: 201,
        body: {
          id: IDS.transfer,
          ...(call.body as object),
          status: 'PENDING',
          failureReason: null,
        },
      }));
    });

    const send = async (body: Record<string, unknown>, status = 201) => {
      const response = await user
        .post('/bff/transfers')
        .set('Idempotency-Key', KEY)
        .send({ recipientToken: await token(), amount: 100, ...body });
      expect(response.status).toBe(status);
      return response;
    };

    it('does not mention contactSaved without saveContact, and never calls the customer to save', async () => {
      const response = await send({}, 201);
      expect(response.body).toEqual({ id: IDS.transfer, status: 'PENDING' });
      expect(t.backend.callsTo('POST', CONTACTS)).toHaveLength(0);
    });

    it('saves the contact after the transfer and answers contactSaved true', async () => {
      t.backend.on('POST', CONTACTS, { status: 201, body: contactDto });
      const response = await send({ saveContact: { name: '  Bruninho ' } }, 201);
      expect(response.body).toEqual({ id: IDS.transfer, status: 'PENDING', contactSaved: true });
      expect(t.backend.callsTo('POST', CONTACTS)[0]!.body).toEqual({
        recipientCustomerId: IDS.otherCustomer,
        name: 'Bruninho',
      });
      expect(response.text).not.toContain(IDS.otherCustomer);
    });

    it.each([
      ['a 500', { status: 500, body: { title: 'boom' } }],
      ['the limit', serviceProblem(422, 'contact-limit-reached', 'x', 'x', '/x')],
      [
        'an invalid recipient',
        serviceProblem(422, 'invalid-contact-recipient', 'x', 'x', '/x', { reason: 'self' }),
      ],
    ])(
      'keeps the transfer and answers contactSaved false when the customer answers %s',
      async (_label, failure) => {
        t.backend.on('POST', CONTACTS, failure);
        const response = await send({ saveContact: { name: 'Bruninho' } }, 201);
        expect(response.body).toEqual({ id: IDS.transfer, status: 'PENDING', contactSaved: false });
      },
    );

    it('keeps the transfer when the customer service is unreachable', async () => {
      t.backend.on('POST', CONTACTS, () => {
        throw new TypeError('fetch failed');
      });
      const response = await send({ saveContact: { name: 'Bruninho' } }, 201);
      expect(response.body.contactSaved).toBe(false);
    });

    it('repeating the request with the same key sends the same contact again, for the customer to deduplicate', async () => {
      t.backend.on('POST', CONTACTS, { status: 200, body: contactDto });
      const recipientToken = await token();
      const body = { recipientToken, amount: 100, saveContact: { name: 'Bruninho' } };
      const first = await user
        .post('/bff/transfers')
        .set('Idempotency-Key', KEY)
        .send(body)
        .expect(201);
      const second = await user
        .post('/bff/transfers')
        .set('Idempotency-Key', KEY)
        .send(body)
        .expect(201);
      expect(second.body).toEqual(first.body);
      const calls = t.backend.callsTo('POST', CONTACTS);
      expect(calls).toHaveLength(2);
      expect(calls[1]!.body).toEqual(calls[0]!.body);
    });

    it.each([[''], ['  '], ['x'.repeat(41)], [7]])(
      'answers 400 invalid_contact_name for the name %j, before creating the transfer',
      async (name) => {
        const response = await send({ saveContact: { name } }, 400);
        expect(response.body.code).toBe('invalid_contact_name');
        expect(t.backend.callsTo('POST', `${transfers}/transfers`)).toHaveLength(0);
      },
    );

    it('answers contactSaved false, without calling the customer, when the saga refuses the transfer', async () => {
      t.backend.on(
        'POST',
        `${transfers}/transfers`,
        serviceProblem(422, 'transfer-failed', 'x', 'x', '/x', { transferId: IDS.transfer }),
      );
      const response = await send({ saveContact: { name: 'Bruninho' } }, 201);
      expect(response.body).toEqual({ id: IDS.transfer, status: 'FAILED', contactSaved: false });
      expect(t.backend.callsTo('POST', CONTACTS)).toHaveLength(0);
    });
  });
});
