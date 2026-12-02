import '@testing-library/jest-dom/vitest';
import { cleanup, configure } from '@testing-library/react';
import { createHash } from 'node:crypto';
import { afterEach, beforeEach, vi } from 'vitest';

// The screens are lazy routes and the files run in parallel: one second is too tight on a busy machine.
configure({ asyncUtilTimeout: 3000 });

afterEach(() => cleanup());

// crypto.subtle.digest runs on the libuv thread pool, shared by every test file of the process: on a
// busy runner it waits longer than any waitFor. The same SHA-256 computed in place never waits.
beforeEach(() => {
  vi.spyOn(crypto.subtle, 'digest').mockImplementation(async (_algorithm, data) => {
    const bytes = ArrayBuffer.isView(data)
      ? new Uint8Array(data.buffer, data.byteOffset, data.byteLength)
      : new Uint8Array(data);
    const hash = createHash('sha256').update(bytes).digest();
    return hash.buffer.slice(hash.byteOffset, hash.byteOffset + hash.byteLength);
  });
});
