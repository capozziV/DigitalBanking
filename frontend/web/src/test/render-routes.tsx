import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { routes } from '@/routes';

// The screens and the shell are lazy routes. Warm their modules once per test file, so the first
// test does not spend its waiting time on the transform of a cold import.
await Promise.all([
  import('@/shell/AppShell'),
  import('@/pages/sign-in/SignInPage'),
  import('@/pages/sign-up/SignUpPage'),
  import('@/pages/complete-profile/CompleteProfilePage'),
  import('@/pages/unavailable/UnavailablePage'),
  import('@/pages/home/HomePage'),
  import('@/pages/statement/StatementPage'),
  import('@/pages/transfer/TransferPage'),
  import('@/pages/notifications/NotificationsPage'),
  import('@/pages/account/AccountPage'),
]);

/** Renders the app's real route table at `path` and returns the router to inspect navigation. */
export function renderRoutes(path: string, onNavigate?: (pathname: string) => void) {
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  // Lazy routes publish more than one state per navigation (loading, then loaded) with the same
  // location object: report each new location, even one to the same address.
  let last = router.state.location;
  if (onNavigate) {
    router.subscribe((state) => {
      if (state.location === last) return;
      last = state.location;
      onNavigate(last.pathname);
    });
  }
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  const view = render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return { router, ...view };
}
