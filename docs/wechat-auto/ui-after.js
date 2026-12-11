const path = require('path');
const fs = require('fs');
const automator = require('miniprogram-automator');

const OUT = path.resolve(__dirname, '..', 'evidence');
const TICKET = (process.env.TICKET || fs.readFileSync(path.join(__dirname, 'ticket.txt'), 'utf8')).trim();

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
    console.log('stack:', (await mp.pageStack()).map((p) => p.path).join(' > '));
    let page = await mp.currentPage();
    page = await mp.reLaunch('/pages/login/login');
    await login(page, 'student');
    page = await mp.switchTab('/pages/orders/orders');
    await page.waitFor(2500);
    const orders = await page.data();
    console.log('student orders:', orders.list.map((o) => o.status).join(','));
    await shot(mp, 'miniprogram-orders-checked.png');
    const cards = await page.$$('.order');
    page = await cards[0].tap();
    await new Promise((r) => setTimeout(r, 2500));
    const ticket = await (await mp.currentPage()).data();
    console.log('ticket status:', ticket.order && ticket.order.status, ticket.order && ticket.order.statusText);
    await shot(mp, 'miniprogram-ticket-checked.png');

    page = await mp.switchTab('/pages/credit/credit');
    await page.waitFor(2500);
    const credit = await page.data();
    console.log('credit:', JSON.stringify(credit.account));
    await shot(mp, 'miniprogram-credit.png');

    page = await mp.reLaunch('/pages/login/login');
    await login(page, 'checker');
    page = await mp.navigateTo('/pages/verify/verify');
    await page.waitFor(1500);
    const input = await page.$('.field-input');
    await input.input(TICKET);
    const buttons = await page.$$('.btn');
    await buttons[buttons.length - 1].tap();
    await new Promise((r) => setTimeout(r, 2500));
    const result = await (await mp.currentPage()).data();
    console.log('duplicate verify:', JSON.stringify(result.result));
    await shot(mp, 'miniprogram-verify-duplicate.png');

    console.log('UI after-flow OK');
  } catch (e) {
    console.error('UI after-flow FAILED:', e && e.stack || e);
    process.exitCode = 1;
  } finally {
    if (mp) {
      try { await mp.close(); } catch (e) { console.error('close error', e.message); }
    }
  }
})();
