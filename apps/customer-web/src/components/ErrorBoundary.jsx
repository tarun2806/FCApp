import { Component } from 'react';

export class ErrorBoundary extends Component {
  constructor(props) {
    super(props);
    this.state = { error: null };
  }

  static getDerivedStateFromError(error) {
    return { error };
  }

  componentDidCatch(error, info) {
    // Never log tokens or request bodies — component stack only.
    console.error('UI error boundary:', error?.message, info?.componentStack);
  }

  render() {
    if (!this.state.error) return this.props.children;
    return (
      <div className="flex min-h-screen flex-col items-center justify-center gap-3 bg-canvas px-6 text-center">
        <h1 className="text-lg font-bold text-ink">Something went wrong</h1>
        <p className="max-w-md text-sm text-muted">
          The page hit an unexpected error. No data was changed — reload or return home.
        </p>
        <div className="flex gap-2">
          <button type="button" className="h-10 rounded-md bg-brand px-4 text-sm font-semibold text-white hover:bg-brand-dark" onClick={() => window.location.reload()}>Reload</button>
          <button type="button" className="h-10 rounded-md border border-line bg-white px-4 text-sm font-semibold hover:bg-brand-soft" onClick={() => { window.location.href = '/'; }}>Home</button>
        </div>
      </div>
    );
  }
}
