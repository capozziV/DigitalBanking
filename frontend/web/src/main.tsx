import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { App } from '@/app';
import { load } from '@/lib/session';
import './index.css';

// Every screen waits for the session (the guards decide on it). Asking for it now, before the
// router loads the screen chunks, runs both at once instead of one after the other.
void load();

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
