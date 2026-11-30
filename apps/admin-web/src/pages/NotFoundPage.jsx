import { Link } from 'react-router-dom';

export default function NotFoundPage() {
  return (
    <div className="flex flex-col items-center gap-3 py-24 text-center">
      <p className="text-5xl">🧭</p>
      <h1 className="text-xl font-bold">Page not found</h1>
      <p className="text-sm text-muted">This admin page doesn't exist or was moved.</p>
      <Link to="/" className="btn-primary mt-2">Back to dashboard</Link>
    </div>
  );
}
