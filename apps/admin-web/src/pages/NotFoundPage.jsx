import { Link } from 'react-router-dom';
import { Compass } from 'lucide-react';

import { FadeIn } from '../components/animate.jsx';

export default function NotFoundPage() {
  return (
    <FadeIn className="flex flex-col items-center gap-3 py-24 text-center">
      <Compass size={40} className="text-muted" strokeWidth={1.5} />
      <h1 className="text-xl font-bold">Page not found</h1>
      <p className="text-sm text-muted">This admin page doesn't exist or was moved.</p>
      <Link to="/" className="btn-primary mt-2">Back to dashboard</Link>
    </FadeIn>
  );
}
