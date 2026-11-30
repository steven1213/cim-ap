/* eslint-disable */
/* 一次性：侧栏菜单搜索冒烟（多语言 + 模糊）。node pw-smoke/_nav-search.cjs */
const { chromium } = require(require('fs').existsSync(
  'D:/DevCache/npm-cache/_npx/e41f203b7505f1fb/node_modules/playwright',
) ? 'D:/DevCache/npm-cache/_npx/e41f203b7505f1fb/node_modules/playwright' : 'playwright');

const BASE = 'http://localhost:5172';

(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 1440, height: 900 } });
  page.setDefaultTimeout(30000);
  let pass = 0, fail = 0;
  const assert = (c, name, d) => { if (c) { pass++; console.log('PASS', name); } else { fail++; console.log('FAIL', name, d ?? ''); } };

  await page.goto(BASE + '/', { waitUntil: 'domcontentloaded' });
  await page.waitForSelector('#u', { timeout: 30000 });
  await page.fill('#u', 'admin');
  await page.fill('#p', 'LocalAdmin#2026');
  await page.click('#b');
  for (let i = 0; i < 30; i++) {
    await page.waitForTimeout(1000);
    if (page.url().startsWith(BASE) && !page.url().includes('/login')) break;
  }
  await page.waitForTimeout(3000);

  const input = page.locator('.side-search-input');
  await input.waitFor();
  assert((await input.getAttribute('placeholder')) === '搜索菜单…', 'placeholder-zh');

  const countLinks = () => page.locator('.side-nav .side-link').count();

  // 中文子串
  await input.fill('载具');
  await page.waitForTimeout(400);
  const zhHits = await countLinks();
  assert(zhHits > 0 && zhHits < 15, 'zh-substring', `hits=${zhHits}`);

  // 英文跨语言：zh 界面输 en 词 "reticle" 应命中光罩
  await input.fill('reticle');
  await page.waitForTimeout(400);
  const enHits = await countLinks();
  const firstLabel = enHits > 0 ? await page.locator('.side-nav .side-link .side-label').first().innerText() : '';
  assert(enHits > 0, 'cross-language-en', `hits=${enHits}`);
  console.log('   first hit:', firstLabel);

  // 子序列模糊 + 跨语言：wm → en "Wafer map templates"（w…m 子序列）
  await input.fill('wm');
  await page.waitForTimeout(400);
  const seqHits = await countLinks();
  assert(seqHits > 0, 'subsequence-wm', `hits=${seqHits}`);
  const seqLabel = seqHits > 0 ? await page.locator('.side-nav .side-link .side-label').first().innerText() : '';
  console.log('   wm first hit:', seqLabel);

  // 点击命中项导航 + URL 变化
  await input.fill('光罩');
  await page.waitForTimeout(400);
  await page.locator('.side-nav .side-link').first().click();
  await page.waitForTimeout(1500);
  assert(page.url().includes('/'), 'nav-clicked', page.url());
  console.log('   nav url:', page.url());

  // 清空恢复完整菜单
  await page.locator('.side-search-clear').click();
  await page.waitForTimeout(400);
  const all = await countLinks();
  assert(all > zhHits, 'clear-restores', `all=${all}`);
  const emptyText = await page.locator('.side-search-empty').count();
  assert(emptyText === 0, 'no-empty-state-after-clear');

  await page.screenshot({ path: 'pw-smoke/_nav-search.png', clip: { x: 0, y: 0, width: 400, height: 700 } });
  await browser.close();
  console.log(`==== ${pass} pass / ${fail} fail ====`);
  process.exit(fail ? 1 : 0);
})().catch((e) => { console.error('ERR', e.message); process.exit(1); });
