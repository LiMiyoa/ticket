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
    await new Promise((r) => setTimeout(r, 8000));
    let page = await mp.reLaunch('/pages/login/login');
    await page.waitFor(1500);
    const buttons = await page.$$('.btn');
    console.log('buttons:', buttons.length);
    await buttons[0].tap(); // 微信一键登录（mock code2Session）
    await new Promise((r) => setTimeout(r, 4500));
    const current = await mp.currentPage();
    console.log('after wechat login:', current.path);
    const data = await current.data();
    console.log('user:', JSON.stringify(data.user));
    await shot(mp, 'miniprogram-wechat-login.png');
    console.log('wechat login UI OK');
  } catch (e) {
    console.error('wechat login UI FAILED:', e && e.stack || e);
    process.exitCode = 1;
  } finally {
    if (mp) {
      try { await mp.close(); } catch (e) { console.error('close error', e.message); }
    }
  }
})();
