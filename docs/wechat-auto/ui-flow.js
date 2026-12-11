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
  console.log('inputs:', inputs.length);
  await inputs[0].input(username);
  await inputs[1].input('123456');
  const buttons = await page.$$('.btn');
  console.log('buttons:', buttons.length);
  await buttons[1].tap();
  await new Promise((r) => setTimeout(r, 3500));
}

(async () => {
  let mp;
  try {
    mp = await automator.connect({ wsEndpoint: 'ws://127.0.0.1:9421' });
    console.log('automation connected');
    await new Promise((r) => setTimeout(r, 8000));
    console.log('stack:', (await mp.pageStack()).map((p) => p.path).join(' > '));

    let page = await mp.reLaunch('/pages/login/login');
    await login(page, 'student');
    console.log('after student login:', (await mp.currentPage()).path);

    page = await mp.switchTab('/pages/orders/orders');
    await page.waitFor(2500);
    const ordersData = await page.data();
    console.log('orders:', ordersData.list.length, ordersData.list.map((o) => o.status).join(','));
    await shot(mp, 'miniprogram-orders.png');

    const orderCards = await page.$$('.order');
    console.log('order cards:', orderCards.length);
    if (orderCards.length) {
      page = await orderCards[0].tap();
      await new Promise((r) => setTimeout(r, 2500));
      console.log('ticket path:', (await mp.currentPage()).path);
      const ticketData = await (await mp.currentPage()).data();
      console.log('ticket status:', ticketData.order && ticketData.order.status,
        'code:', ticketData.order && ticketData.order.ticketCode);
      await shot(mp, 'miniprogram-ticket.png');
    }

    // checker 登录并核销
    page = await mp.reLaunch('/pages/login/login');
    await login(page, 'checker');
    console.log('after checker login:', (await mp.currentPage()).path);
    page = await mp.navigateTo('/pages/verify/verify');
    await page.waitFor(1500);
    const verifyInputs = await page.$$('.field-input');
    await verifyInputs[0].input(TICKET);
    const verifyButtons = await page.$$('.btn');
    console.log('verify buttons:', verifyButtons.length);
    await verifyButtons[verifyButtons.length - 1].tap();
    await new Promise((r) => setTimeout(r, 3000));
    const verifyData = await (await mp.currentPage()).data();
    console.log('verify result:', JSON.stringify(verifyData.result));
    await shot(mp, 'miniprogram-verify.png');

    console.log('UI flow OK');
  } catch (e) {
    console.error('UI flow FAILED:', e && e.stack || e);
    process.exitCode = 1;
  } finally {
    if (mp) {
      try { await mp.close(); } catch (e) { console.error('close error', e.message); }
    }
  }
})();
