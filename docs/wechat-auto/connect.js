const path = require('path');
const fs = require('fs');
const automator = require('miniprogram-automator');

const OUT = path.resolve(__dirname, '..', 'evidence');

async function shot(mp, name) {
  const file = path.join(OUT, name);
  await mp.screenshot({ path: file });
  console.log('screenshot:', file, fs.statSync(file).size);
}

(async () => {
  let mp;
  try {
    mp = await automator.connect({ wsEndpoint: 'ws://127.0.0.1:9421' });
    console.log('automation connected');
    await new Promise((r) => setTimeout(r, 8000));
    const stack = await mp.pageStack();
    console.log('page stack:', stack.map((p) => p.path).join(' > '));
    let page = await mp.currentPage();
    console.log('current path:', page.path);
    await page.waitFor(3000);
    const indexData = await page.data();
    console.log('index total:', indexData.total, 'list:', (indexData.list || []).length);
    console.log('first title:', indexData.list && indexData.list[0] && indexData.list[0].title);
    await shot(mp, 'miniprogram-index.png');

    page = await mp.navigateTo('/pages/detail/detail?id=1');
    await page.waitFor(3000);
    const detailData = await page.data();
    console.log('detail path:', page.path);
    console.log('detail title:', detailData.activity && detailData.activity.title);
    await shot(mp, 'miniprogram-detail.png');

    page = await mp.reLaunch('/pages/login/login');
    await page.waitFor(2000);
    console.log('login path:', page.path);
    await shot(mp, 'miniprogram-login.png');

    console.log('UI smoke OK');
  } catch (e) {
    console.error('UI smoke FAILED:', e && e.stack || e);
    process.exitCode = 1;
  } finally {
    if (mp) {
      try { await mp.close(); } catch (e) { console.error('close error', e.message); }
    }
  }
})();
