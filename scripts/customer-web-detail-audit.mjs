import { chromium } from '@playwright/test';

const BASE = process.env.F2C_WEB_URL || 'http://localhost:5173';
const browser = await chromium.launch();
const ctx = await browser.newContext({ viewport: { width: 400, height: 916 }, isMobile: true, hasTouch: true });
const page = await ctx.newPage();
const errors = [];
page.on('pageerror', (e) => errors.push(e.message));
await page.goto(BASE + '/', { waitUntil: 'domcontentloaded' });
await page.waitForTimeout(4000);

const report = await page.evaluate(() => {
  const out = {};
  const de = document.documentElement;
  out.viewport = { clientW: de.clientWidth, scrollW: de.scrollWidth };

  // Header
  const header = document.querySelector('header');
  if (header) {
    const row = header.querySelector('div.mx-auto') || header.firstElementChild;
    out.header = {
      height: Math.round(header.getBoundingClientRect().height),
      children: [...row.children].map((el) => ({
        tag: el.tagName.toLowerCase(),
        text: (el.textContent || '').trim().slice(0, 40),
        w: Math.round(el.getBoundingClientRect().width),
        x: Math.round(el.getBoundingClientRect().x),
      })),
    };
  }

  // Hero
  const hero = document.querySelector('section.overflow-hidden');
  if (hero) {
    const r = hero.getBoundingClientRect();
    out.hero = { h: Math.round(r.height), w: Math.round(r.width), text: hero.textContent.trim().slice(0, 120) };
  }

  // Category cards
  const catLinks = [...document.querySelectorAll('section a[href^="/c/"]')];
  out.categories = catLinks.slice(0, 8).map((a) => {
    const r = a.getBoundingClientRect();
    return { name: a.textContent.trim(), w: Math.round(r.width), h: Math.round(r.height) };
  });

  // Product cards
  const cards = [...document.querySelectorAll('a[href^="/p/"]')].slice(0, 6).map((a) => {
    const card = a.closest('div.group') || a.parentElement;
    const img = a.querySelector('img');
    const cr = card.getBoundingClientRect();
    const ir = a.getBoundingClientRect();
    return {
      name: (a.textContent || '').trim().slice(0, 30) || img?.alt,
      cardW: Math.round(cr.width), cardH: Math.round(cr.height),
      imgBox: { w: Math.round(ir.width), h: Math.round(ir.height) },
      imgNatural: img ? { w: img.naturalWidth, h: img.naturalHeight, src: img.src.slice(-60) } : null,
      imgClass: img?.className,
    };
  });
  out.productCards = cards;

  // Grid
  const grid = document.querySelector('.grid.grid-cols-2');
  if (grid) {
    const cs = getComputedStyle(grid);
    out.grid = { cols: cs.gridTemplateColumns, gap: cs.gap, children: grid.children.length };
  }

  // Sections spacing
  out.sections = [...document.querySelectorAll('main > div > section, main section')].map((s) => {
    const r = s.getBoundingClientRect();
    return { h: Math.round(r.height), top: Math.round(r.top + scrollY) };
  }).slice(0, 10);

  return out;
});
console.log(JSON.stringify(report, null, 1));
console.log('pageerrors:', errors);
await browser.close();
