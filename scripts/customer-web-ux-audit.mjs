import { chromium } from '@playwright/test';

const BASE = process.env.F2C_WEB_URL || 'http://localhost:5173';
const PAGES = ['/', '/products', '/location', '/login', '/cart', '/p/tomato?storeId=1', '/c/fruits', '/orders', '/account', '/support'];
const browser = await chromium.launch();
const ctx = await browser.newContext({ viewport: { width: 400, height: 916 }, isMobile: true, hasTouch: true });
const page = await ctx.newPage();
for (const path of PAGES) {
  try {
    await page.goto(BASE + path, { waitUntil: 'domcontentloaded', timeout: 20000 });
    await page.waitForTimeout(2500);
    const r = await page.evaluate(() => {
      const brokenImgs = [...document.querySelectorAll('img')]
        .filter((i) => i.complete && i.naturalWidth === 0)
        .map((i) => i.src.slice(-60));
      const clipped = [];
      for (const el of document.querySelectorAll('h1,h2,h3,p,span,a,button,label')) {
        if (el.children.length === 0 && el.scrollWidth > el.clientWidth + 2 && el.clientWidth > 0) {
          const cs = getComputedStyle(el);
          if (cs.overflow !== 'visible' || el.className.includes('truncate') || el.className.includes('line-clamp')) continue;
          clipped.push(`${el.tagName.toLowerCase()}:"${(el.textContent || '').trim().slice(0, 40)}"`);
        }
      }
      // tiny tap targets: visible buttons/links under 36px in either dimension
      const tiny = [];
      for (const el of document.querySelectorAll('a[href],button')) {
        const rect = el.getBoundingClientRect();
        const cs = getComputedStyle(el);
        if (rect.width === 0 || cs.display === 'none' || cs.visibility === 'hidden') continue;
        if (rect.height < 30 && rect.width < 60) tiny.push(`${el.tagName.toLowerCase()}:"${(el.textContent || el.getAttribute('aria-label') || '').trim().slice(0, 30)}" ${Math.round(rect.width)}x${Math.round(rect.height)}`);
      }
      return { brokenImgs: brokenImgs.slice(0, 5), clipped: clipped.slice(0, 8), tiny: tiny.slice(0, 10), title: document.title };
    });
    console.log(`\n=== ${path} ===`);
    console.log('brokenImgs:', JSON.stringify(r.brokenImgs));
    console.log('clipped:', JSON.stringify(r.clipped));
    console.log('tiny:', JSON.stringify(r.tiny));
  } catch (e) {
    console.log(`\n=== ${path} === ERROR ${e.message}`);
  }
}
await browser.close();
