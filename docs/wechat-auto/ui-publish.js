const path = require('path');
const fs = require('fs');
const automator = require('miniprogram-automator');
const OUT = path.resolve(__dirname, '..', 'evidence');

async function shot(mp, name) {
  const file = path.join(OUT, name);
  await mp.screenshot({ path: file });
  console.log('screenshot:', file, fs.statSync(file).size);
}

async function login(page, username) {
  await page.waitFor(1500);
  const inputs = await page.$$('.field-input');
  await inputs[0].input(username);
  await inputs[1].input('123456');
  const buttons = await page.$$('.btn');
  await buttons[1].tap();
  await new Promise((r) => setTimeout(r, 3500));
}

(async () => {
  let mp;
  try {
    mp = await automator.connect({ wsEndpoint: 'ws://127.0.0.1:9421' });
    await new Promise((r) => setTimeout(r, 8000));
    let page = await mp.reLaunch('/pages/login/login');
    await login(page, 'organizer');
    await shot(mp, 'miniprogram-mine-organizer.png');
    page = await mp.navigateTo('/pages/publish/publish');
    await page.waitFor(2000);
    const data = await page.data();
    console.log('publish path:', (await mp.currentPage()).path);
    console.log('publish data keys:', Object.keys(data).join(','));
    await shot(mp, 'miniprogram-publish.png');
    console.log('publish UI OK');
  } catch (e) {
    console.error('publish UI FAILED:', e && e.stack || e);
    process.exitCode = 1;
  } finally {
    if (mp) {
      try { await mp.close(); } catch (e) { console.error('close error', e.message); }
    }
  }
})();
