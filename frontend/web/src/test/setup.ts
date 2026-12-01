import '@testing-library/jest-dom/vitest';
import { cleanup, configure } from '@testing-library/react';
import { afterEach } from 'vitest';

// The screens are lazy routes and the files run in parallel: one second is too tight on a busy machine.
configure({ asyncUtilTimeout: 3000 });

afterEach(() => cleanup());
