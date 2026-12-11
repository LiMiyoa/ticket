const path = require('path');
const fs = require('fs');
const automator = require('miniprogram-automator');
const OUT = path.resolve(__dirname, '..', 'evidence');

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
    await login(page, 'student');
    page = await mp.switchTab('/pages/credit/credit');
    await page.waitFor(2500);
    const data = await page.data();
    console.log('credit:', JSON.stringify(data.account));
    console.log('logs:', (data.logs || []).length);
    const file = path.join(OUT, 'miniprogram-demo-segment5.png');
    await mp.screenshot({ path: file });
    console.log('screenshot:', file, fs.statSync(file).size);
    console.log('prepared: student credit page open');
  } catch (e) {
    console.error('prepare segment5 FAILED:', e && e.stack || e);
    process.exitCode = 1;
  } finally {
    if (mp) {
      try { await mp.disconnect(); } catch (e) { console.error('disconnect error', e.message); }
    }
  }
})();
