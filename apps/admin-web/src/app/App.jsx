import { RouterProvider, createBrowserRouter } from 'react-router-dom';

import { routes } from './router.jsx';
import { ErrorBoundary } from '../components/ErrorBoundary.jsx';

export const router = createBrowserRouter(routes);

export default function App() {
  return (
    <ErrorBoundary>
      <RouterProvider router={router} />
    </ErrorBoundary>
  );
}
