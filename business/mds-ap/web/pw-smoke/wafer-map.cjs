/* eslint-disable */
/**
 * V44 域 pw 冒烟：Wafer Map 模板页 + 光罩库位字段。
 *   1. IAM 本地口令登录 → MDS
 *   2. Wafer Map 模板页：种子两条可见 → UI 新建（编码/名称/网格）→ 保存 →
 *      编辑改网格 → 保存 → 刷新后查看态持久化断言
 *   3. 光罩页：种子光罩可见 → 编辑填架位/槽位 → 保存 → 刷新后查看态持久化断言
 * 运行：node pw-smoke/wafer-map.cjs
 */
const { chromium } = require(require('fs').existsSync(
  'D:/DevCache/npm-cache/_npx/e41f203b7505f1fb/node_modules/playwright',
) ? 'D:/DevCache/npm-cache/_npx/e41f203b7505f1fb/node_modules/playwright' : 'playwright');

const BASE = 'http://localhost:5172';
const API = 'http://localhost:8082/api/v1/mds';
const ADMIN_PASSWORD = 'LocalAdmin#2026';
const CODE = 'WM-IT-SMOKE-' + (Date.now() % 100000); // 随机化：残留数据不撞唯一键

let pass = 0;
let fail = 0;
const failures = [];
function ok(name) { pass++; console.log(`PASS ${name}`); }
function bad(name, e) { fail++; failures.push(`${name}: ${e}`); console.log(`FAIL ${name}: ${e}`); }
function assert(cond, name, detail) {
  if (cond) ok(name); else bad(name, detail ?? 'assertion failed');
}

async function api(token, method, url, body) {
  const res = await fetch(API + url, {
    method,
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await res.text();
  let json = null;
  try { json = JSON.parse(text); } catch { /* ignore */ }
  return { status: res.status, json };
}

(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage();
  page.setDefaultTimeout(15000);

  try {
    // ---------- 登录（IAM 本地口令） ----------
    await page.goto(BASE + '/', { waitUntil: 'domcontentloaded' });
    await page.waitForSelector('#u', { timeout: 30000 });
    await page.fill('#u', 'admin');
    await page.fill('#p', ADMIN_PASSWORD);
    await page.click('#b');
    for (let i = 0; i < 30; i++) {
      await page.waitForTimeout(1000);
      const url = page.url();
      if (url.startsWith(BASE) && !url.includes('/login')) break;
    }
    await page.waitForTimeout(3000);
    const token = await page.evaluate(() => {
      const raw = localStorage.getItem('mds-auth');
      if (!raw) return null;
      try { return JSON.parse(raw)?.state?.token ?? null; } catch { return null; }
    });
    assert(!!token, 'login-token', 'localStorage[mds-auth] has no token');
    if (!token) throw new Error('no token, abort');

    // ---------- API 前置确认：种子两条 + 端点可用 ----------
    const list0 = await api(token, 'GET', '/wafer-map-templates');
    assert(list0.status === 200, 'api-list-200', `status=${list0.status}`);
    const codes0 = (list0.json?.data ?? []).map((t) => t.templateCode);
    assert(codes0.includes('WM-6IN-STD') && codes0.includes('WM-8IN-DENSE'),
      'seed-templates-visible', codes0.join(','));

    // ---------- 2. Wafer Map 模板页：UI 新建 ----------
    await page.goto(BASE + '/wafer-maps', { waitUntil: 'domcontentloaded' });
    await page.getByRole('button', { name: '新建' }).first().waitFor({ timeout: 15000 });
    await page.getByRole('button', { name: '新建' }).first().click();
    await page.waitForSelector('#f-templateCode', { timeout: 10000 });
    await page.fill('#f-templateCode', CODE);
    await page.fill('#f-templateName', '冒烟模板');
    await page.fill('#f-gridRows', '15');
    await page.fill('#f-gridCols', '12');
    await page.locator('.op-detail-actions .btn', { hasText: '保存' }).click();
    await page.locator('.op-detail-actions .btn', { hasText: '编辑' }).waitFor({ timeout: 15000 });
    ok('wafermap-created');

    // ---------- 编辑：改名称 + 网格 + die 尺寸 ----------
    await page.locator('.op-detail-actions .btn', { hasText: '编辑' }).click();
    await page.waitForSelector('#f-templateName', { timeout: 10000 });
    // 编码建后不可改（disabled）
    const codeDisabled = await page.locator('#f-templateCode').isDisabled();
    assert(codeDisabled, 'code-immutable-in-edit', `disabled=${codeDisabled}`);
    await page.fill('#f-templateName', '冒烟模板·改');
    await page.fill('#f-gridRows', '21');
    await page.fill('#f-gridCols', '17');
    await page.fill('#f-dieWidthUm', '8000');
    await page.fill('#f-dieHeightUm', '8200');
    await page.locator('.op-detail-actions .btn', { hasText: '保存' }).click();
    await page.locator('.op-detail-actions .btn', { hasText: '编辑' }).waitFor({ timeout: 15000 });
    await page.waitForTimeout(800);
    // FormGrid 查看态为 disabled input——值不在 innerText，断言 inputValue
    const nameV = await page.locator('#f-templateName').inputValue();
    const rowsV = await page.locator('#f-gridRows').inputValue();
    const colsV = await page.locator('#f-gridCols').inputValue();
    assert(nameV === '冒烟模板·改' && rowsV === '21' && colsV === '17',
      'wafermap-updated-view', `${nameV}/${rowsV}x${colsV}`);

    // ---------- 刷新后重新选中 → 持久化 ----------
    await page.reload({ waitUntil: 'domcontentloaded' });
    await page.getByRole('button', { name: '新建' }).first().waitFor({ timeout: 15000 });
    await page.locator('tr', { hasText: CODE }).first().click();
    await page.waitForSelector('#f-templateName', { timeout: 10000 });
    const nameV2 = await page.locator('#f-templateName').inputValue();
    const dieW = await page.locator('#f-dieWidthUm').inputValue();
    assert(nameV2 === '冒烟模板·改' && dieW === '8000', 'wafermap-persisted', `${nameV2}/${dieW}`);

    // ---------- 3. 光罩页：库位字段贯通 ----------
    await page.goto(BASE + '/reticles', { waitUntil: 'domcontentloaded' });
    await page.getByRole('button', { name: '新建' }).first().waitFor({ timeout: 15000 });
    await page.locator('tr', { hasText: 'RT-LT-001' }).first().click();
    await page.waitForTimeout(1200);
    await page.locator('.op-detail-actions .btn', { hasText: '编辑' }).first().click();
    await page.waitForSelector('#f-shelf', { timeout: 10000 });
    await page.fill('#f-shelf', 'S07-R1');
    await page.fill('#f-slot', '5');
    await page.locator('.op-detail-actions .btn', { hasText: '保存' }).click();
    await page.locator('.op-detail-actions .btn', { hasText: '编辑' }).waitFor({ timeout: 15000 });
    await page.waitForTimeout(800);
    const shelfV = await page.locator('#f-shelf').inputValue();
    const slotV = await page.locator('#f-slot').inputValue();
    assert(shelfV === 'S07-R1' && slotV === '5',
      'reticle-shelf-slot-saved', `${shelfV}/${slotV}`);

    await page.reload({ waitUntil: 'domcontentloaded' });
    await page.getByRole('button', { name: '新建' }).first().waitFor({ timeout: 15000 });
    await page.locator('tr', { hasText: 'RT-LT-001' }).first().click();
    await page.waitForSelector('#f-shelf', { timeout: 10000 });
    const shelfV2 = await page.locator('#f-shelf').inputValue();
    assert(shelfV2 === 'S07-R1', 'reticle-shelf-persisted', shelfV2);

    // ---------- 清理：删冒烟模板（API） ----------
    const list1 = await api(token, 'GET', '/wafer-map-templates?keyword=' + CODE);
    const id = list1.json?.data?.[0]?.id;
    if (id) {
      const del = await api(token, 'DELETE', '/wafer-map-templates/' + id);
      assert(del.status === 200, 'smoke-template-cleaned', `status=${del.status}`);
    }
  } catch (e) {
    bad('fatal', e.message ?? String(e));
    try {
      await page.screenshot({ path: 'pw-smoke/wafer-map-failure.png', fullPage: true });
      console.log('[screenshot] pw-smoke/wafer-map-failure.png');
    } catch { /* ignore */ }
  } finally {
    await browser.close();
  }

  console.log(`\n==== ${pass} pass / ${fail} fail ====`);
  if (failures.length) {
    console.log(failures.join('\n'));
    process.exitCode = 1;
  }
})();
