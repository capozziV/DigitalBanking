import { Navigate, type RouteObject } from 'react-router';
import { CustomerOnly, GuestOnly, UnregisteredOnly } from '@/shell/guards';
import { RootLayout, type RouteHandle } from '@/shell/RootLayout';

const titled = (title: string): RouteHandle => ({ title });

/**
 * The paths are the same as the Angular app's: nginx and the e2e tests depend on them. Every
 * screen and the customer shell load on demand, so the entry chunk holds only React, the router,
 * the session and the guards (budget: 250 KB gzip of initial JavaScript).
 */
export const routes: RouteObject[] = [
  {
    element: <RootLayout />,
    children: [
      {
        path: 'indisponivel',
        handle: titled('Indisponível'),
        lazy: async () => ({
          Component: (await import('@/pages/unavailable/UnavailablePage')).UnavailablePage,
        }),
      },
      {
        element: <GuestOnly />,
        children: [
          {
            path: 'entrar',
            handle: titled('Entrar'),
            lazy: async () => ({
              Component: (await import('@/pages/sign-in/SignInPage')).SignInPage,
            }),
          },
          {
            path: 'criar-conta',
            handle: titled('Criar conta'),
            lazy: async () => ({
              Component: (await import('@/pages/sign-up/SignUpPage')).SignUpPage,
            }),
          },
        ],
      },
      {
        element: <UnregisteredOnly />,
        children: [
          {
            path: 'completar-cadastro',
            handle: titled('Completar cadastro'),
            lazy: async () => ({
              Component: (await import('@/pages/complete-profile/CompleteProfilePage'))
                .CompleteProfilePage,
            }),
          },
        ],
      },
      {
        path: '/',
        element: <CustomerOnly />,
        children: [
          {
            lazy: async () => ({ Component: (await import('@/shell/AppShell')).AppShell }),
            children: [
              { index: true, element: <Navigate to="/inicio" replace /> },
              {
                path: 'inicio',
                handle: titled('Início'),
                lazy: async () => ({ Component: (await import('@/pages/home/HomePage')).HomePage }),
              },
              {
                path: 'extrato',
                handle: titled('Extrato'),
                lazy: async () => ({
                  Component: (await import('@/pages/statement/StatementPage')).StatementPage,
                }),
              },
              {
                path: 'transferir',
                handle: titled('Transferir'),
                lazy: async () => ({
                  Component: (await import('@/pages/transfer/TransferPage')).TransferPage,
                }),
              },
              {
                path: 'contatos',
                handle: titled('Contatos'),
                lazy: async () => ({
                  Component: (await import('@/pages/contacts/ContactsPage')).ContactsPage,
                }),
              },
              { path: 'avisos', element: <Navigate to="/notificacoes" replace /> },
              {
                path: 'notificacoes',
                handle: titled('Notificações'),
                lazy: async () => ({
                  Component: (await import('@/pages/notifications/NotificationsPage'))
                    .NotificationsPage,
                }),
              },
              {
                path: 'minha-conta',
                handle: titled('Minha conta'),
                lazy: async () => ({
                  Component: (await import('@/pages/account/AccountPage')).AccountPage,
                }),
              },
            ],
          },
        ],
      },
      { path: '*', element: <Navigate to="/" replace /> },
    ],
  },
];
