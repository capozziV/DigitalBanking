import { IDS, URLS, serviceProblem } from '../testing/bodies.js';
import { createTestApp, type SignedIn, type TestApp } from '../testing/test-app.js';

const CONTACTS = `${URLS.customer}/customers/me/contacts`;
const contactDto = {
  id: IDS.contact,
  recipientCustomerId: IDS.otherCustomer,
  name: 'Bruninho',
  recipientName: 'Bruno Lima',
  phone: '+5521912345678',
};

describe('contacts', () => {
  let t: TestApp;
  let user: SignedIn;

  beforeEach(async () => {
    t = await createTestApp();
    user = await t.signIn();
  });
  afterEach(() => t.close());

  describe('GET /bff/contacts', () => {
    it('lists the contacts with the contact id, the name and the phone, and no customer id', async () => {
      t.backend.on('GET', CONTACTS, { body: [contactDto] });
      const response = await user.get('/bff/contacts').expect(200);
      expect(response.body).toEqual({
        contacts: [{ id: IDS.contact, name: 'Bruninho', phone: '+5521912345678' }],
      });
    });

    it('answers an empty list', async () => {
      t.backend.on('GET', CONTACTS, { body: [] });
      const response = await user.get('/bff/contacts').expect(200);
      expect(response.body).toEqual({ contacts: [] });
    });

    it('does not hide a failure of the customer service', async () => {
      t.backend.on('GET', CONTACTS, { status: 500, body: { title: 'boom' } });
      await user.get('/bff/contacts').expect(500);
    });
  });

  describe('PATCH /bff/contacts/:id', () => {
    it('renames and answers the same shape as the list', async () => {
      t.backend.on('PATCH', `${CONTACTS}/${IDS.contact}`, (call) => ({
        body: { ...contactDto, name: (call.body as { name: string }).name },
      }));
      const response = await user
        .patch(`/bff/contacts/${IDS.contact}`)
        .send({ name: '  Bruno do futebol ' })
        .expect(200);
      expect(response.body).toEqual({
        id: IDS.contact,
        name: 'Bruno do futebol',
        phone: '+5521912345678',
      });
      expect(t.backend.callsTo('PATCH', `${CONTACTS}/${IDS.contact}`)[0]!.body).toEqual({
        name: 'Bruno do futebol',
      });
    });

    it.each([[''], ['   '], ['x'.repeat(41)], [42], [undefined]])(
      'refuses the name %j without calling the customer service',
      async (name) => {
        const response = await user
          .patch(`/bff/contacts/${IDS.contact}`)
          .send({ name })
          .expect(400);
        expect(response.body.code).toBe('invalid_contact_name');
        expect(response.body.message).toMatch(/1 a 40/);
        expect(t.backend.calls).toHaveLength(0);
      },
    );

    it('accepts a name of exactly 40 characters', async () => {
      t.backend.on('PATCH', `${CONTACTS}/${IDS.contact}`, { body: contactDto });
      await user
        .patch(`/bff/contacts/${IDS.contact}`)
        .send({ name: 'x'.repeat(40) })
        .expect(200);
    });

    it('answers 400 for an id that is not a UUID, without calling the customer service', async () => {
      const response = await user.patch('/bff/contacts/abc').send({ name: 'Ana' }).expect(400);
      expect(response.body.code).toBe('invalid_id');
      expect(t.backend.calls).toHaveLength(0);
    });

    it('maps contact-not-found', async () => {
      t.backend.on(
        'PATCH',
        `${CONTACTS}/${IDS.contact}`,
        serviceProblem(404, 'contact-not-found', 'Contact not found', 'x', '/x'),
      );
      const response = await user
        .patch(`/bff/contacts/${IDS.contact}`)
        .send({ name: 'Ana' })
        .expect(404);
      expect(response.body).toEqual({
        code: 'contact_not_found',
        message: 'Contato não encontrado.',
      });
    });
  });

  describe('DELETE /bff/contacts/:id', () => {
    it('answers 204', async () => {
      t.backend.on('DELETE', `${CONTACTS}/${IDS.contact}`, { status: 204 });
      const response = await user.delete(`/bff/contacts/${IDS.contact}`).expect(204);
      expect(response.text).toBe('');
    });

    it('maps contact-not-found when it was already deleted', async () => {
      t.backend.on(
        'DELETE',
        `${CONTACTS}/${IDS.contact}`,
        serviceProblem(404, 'contact-not-found', 'Contact not found', 'x', '/x'),
      );
      const response = await user.delete(`/bff/contacts/${IDS.contact}`).expect(404);
      expect(response.body.code).toBe('contact_not_found');
    });

    it('answers 400 for an id that is not a UUID', async () => {
      await user.delete('/bff/contacts/abc').expect(400);
      expect(t.backend.calls).toHaveLength(0);
    });
  });

  describe('error mapping of the customer service', () => {
    it('maps the contact limit', async () => {
      t.backend.on(
        'PATCH',
        `${CONTACTS}/${IDS.contact}`,
        serviceProblem(422, 'contact-limit-reached', 'Limit', 'x', '/x'),
      );
      const response = await user
        .patch(`/bff/contacts/${IDS.contact}`)
        .send({ name: 'Ana' })
        .expect(422);
      expect(response.body.code).toBe('contact_limit_reached');
    });

    it.each([
      ['self', /você mesmo/i],
      ['no_open_account', /conta aberta/i],
    ])('maps the invalid recipient with reason %s', async (reason, message) => {
      t.backend.on(
        'PATCH',
        `${CONTACTS}/${IDS.contact}`,
        serviceProblem(422, 'invalid-contact-recipient', 'Invalid', 'x', '/x', { reason }),
      );
      const response = await user
        .patch(`/bff/contacts/${IDS.contact}`)
        .send({ name: 'Ana' })
        .expect(422);
      expect(response.body.code).toBe('invalid_contact_recipient');
      expect(response.body.message).toMatch(message);
    });

    it('maps a validation error of the customer service to invalid_contact_name', async () => {
      t.backend.on(
        'PATCH',
        `${CONTACTS}/${IDS.contact}`,
        serviceProblem(400, 'validation-error', 'Validation', 'x', '/x'),
      );
      const response = await user
        .patch(`/bff/contacts/${IDS.contact}`)
        .send({ name: 'Ana' })
        .expect(400);
      expect(response.body.code).toBe('invalid_contact_name');
    });
  });
});
