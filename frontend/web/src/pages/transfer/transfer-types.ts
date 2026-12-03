export interface Recipient {
  recipientName: string;
  recipientToken: string;
  /** The recipient is already a contact. */
  isContact: boolean;
  /** Only a recipient found by the typed phone, and not yet a contact, may be saved. */
  canSaveContact: boolean;
}

export interface TransferStatus {
  id: string;
  status: string;
  reason?: string | null;
  /** Present only when the customer asked to save the recipient as a contact. */
  contactSaved?: boolean;
}

export type TransferStep = 'phone' | 'amount' | 'confirm' | 'result';

const FINAL_STATUSES = ['COMPLETED', 'FAILED', 'COMPENSATED'];

export const isFinalStatus = (status: string): boolean => FINAL_STATUSES.includes(status);
