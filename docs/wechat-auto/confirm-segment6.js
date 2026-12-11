const path = require('path');
const fs = require('fs');
const automator = require('miniprogram-automator');
const OUT = path.resolve(__dirname, '..', 'evidence');

(async () => {
  let mp;
  try {
    mp = await automator.connect({ wsEndpoint: 'ws://127.0.0.1:9421' });
    await new Promise((r) => setTimeout(r, 8000));
    let page = await mp.currentPage();
    console.log('current:', page.path);
    if (page.path !== 'pages/index/index') {
      page = await mp.switchTab('/pages/index/index');
      await page.waitFor(2000);
    }
    const data = await page.data();
    console.log('index total:', data.total, 'list:', (data.list || []).length);
    const file = path.join(OUT, 'miniprogram-demo-segment6.png');
    await mp.screenshot({ path: file });
    console.log('screenshot:', file, fs.statSync(file).size);
  } catch (e) {
    console.error('confirm FAILED:', e && e.stack || e);
    process.exitCode = 1;
  } finally {
    if (mp) {
      try { await mp.disconnect(); } catch (e) { console.error('disconnect error', e.message); }
    }
  }
})();
