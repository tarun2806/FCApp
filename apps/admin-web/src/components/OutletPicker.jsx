import { Card, EmptyState } from './ui.jsx';

/**
 * Shown on outlet-scoped pages when the global context is "All outlets".
 * Renders one card per accessible outlet; picking one sets the global
 * outlet context so every page stays in sync.
 */
export default function OutletPicker({ stores, onPick, hint }) {
  if (!stores?.length) {
    return <EmptyState title="No outlets available" hint="You don't have access to any outlets." />;
  }
  return (
    <div>
      <EmptyState
        title="Select an outlet"
        hint={hint || 'This page works on one outlet at a time. Pick one to continue — the choice applies across the dashboard.'}
      />
      <div className="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
        {stores.map((s) => (
          <Card key={s.id} className="p-4">
            <p className="text-sm font-semibold">{s.name}</p>
            <p className="mt-0.5 text-xs text-muted">{[s.area, s.pincode].filter(Boolean).join(' · ') || s.code}</p>
            <button onClick={() => onPick(s.id)}
              className="btn-primary mt-3 !px-3 !py-1.5 text-xs">
              Manage {s.name}
            </button>
          </Card>
        ))}
      </div>
    </div>
  );
}
