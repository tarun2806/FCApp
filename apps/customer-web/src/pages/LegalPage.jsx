import { useMemo } from 'react';
import { Link } from 'react-router-dom';

import { ABOUT, CONTACT, FAQ, LAST_UPDATED, LEGAL_STATUS, POLICIES } from '../content/legal.js';

function Toc({ sections }) {
  return (
    <nav className="mb-6 rounded-md border border-line bg-white p-4 text-sm shadow-card" aria-label="On this page">
      <p className="mb-2 text-xs font-bold uppercase tracking-wider text-muted">On this page</p>
      <ol className="space-y-1">
        {sections.map(([h], i) => (
          <li key={h}><a href={`#s${i}`} className="text-brand hover:underline">{h}</a></li>
        ))}
      </ol>
    </nav>
  );
}

function Shell({ title, children }) {
  return (
    <article className="mx-auto max-w-3xl px-4 py-8">
      <h1 className="text-2xl font-bold">{title}</h1>
      <p className="mt-1 text-xs text-muted">Last updated: {LAST_UPDATED} · {LEGAL_STATUS}</p>
      {children}
    </article>
  );
}

function PolicyBody({ sections }) {
  return (
    <>
      <Toc sections={sections} />
      {sections.map(([h, body], i) => (
        <section key={h} id={`s${i}`} className="mt-6 scroll-mt-20">
          <h2 className="text-lg font-semibold">{h}</h2>
          <p className="mt-2 whitespace-pre-line text-sm leading-relaxed text-ink-soft">{body}</p>
        </section>
      ))}
    </>
  );
}

export default function LegalPage({ kind }) {
  const meta = useMemo(() => {
    if (POLICIES[kind]) return { title: POLICIES[kind].title, body: <PolicyBody sections={POLICIES[kind].sections} /> };
    if (kind === 'faq') return {
      title: 'Frequently Asked Questions',
      body: <div className="mt-6 space-y-4">{FAQ.map(([q, a], i) => (
        <details key={i} className="rounded-md border border-line bg-white p-4">
          <summary className="cursor-pointer text-sm font-semibold">{q}</summary>
          <p className="mt-2 text-sm text-ink-soft">{a}</p>
        </details>))}</div>,
    };
    if (kind === 'about') return {
      title: ABOUT.title,
      body: <div className="mt-4 space-y-3">{ABOUT.paragraphs.map((p, i) => <p key={i} className="text-sm leading-relaxed text-ink-soft">{p}</p>)}
        <p className="pt-2 text-xs text-muted">{LEGAL_STATUS}</p></div>,
    };
    if (kind === 'contact') return {
      title: CONTACT.title,
      body: <div className="mt-4 rounded-md border border-line bg-white p-5 text-sm shadow-card">
        {CONTACT.lines.map((l, i) => <p key={i} className="py-1">{l}</p>)}
        <p className="mt-3 border-t border-line pt-3 text-muted">{CONTACT.note}</p>
        <p className="mt-2 text-xs text-muted">Bracketed details are pending business confirmation.</p>
        <Link to="/support" className="mt-3 inline-block font-semibold text-brand hover:underline">Open Help & Support →</Link>
      </div>,
    };
    return null;
  }, [kind]);
  if (!meta) return null;
  return <Shell title={meta.title}>{meta.body}</Shell>;
}
