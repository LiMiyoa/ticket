const { BASE_URL, TOKEN_KEY } = require('./config');

/**
 * 统一请求封装：
 * 1. 自动带 JWT
 * 2. 统一解包 Result（code === 0 视为成功）
 * 3. 401 自动清理登录态并跳转登录页
 */
function request(options) {
  return new Promise((resolve, reject) => {
    const token = wx.getStorageSync(TOKEN_KEY);
    wx.request({
      url: BASE_URL + options.url,
      method: options.method || 'GET',
      data: options.data || {},
      header: Object.assign(
        { 'Content-Type': 'application/json' },
        token ? { Authorization: 'Bearer ' + token } : {},
        options.header || {}
      ),
      success(res) {
        if (res.statusCode === 401) {
          wx.removeStorageSync(TOKEN_KEY);
          wx.removeStorageSync('campus_user');
          if (!options.silent) {
            wx.showToast({ title: '登录已过期，请重新登录', icon: 'none' });
          }
          setTimeout(() => wx.navigateTo({ url: '/pages/login/login' }), 600);
          reject({ code: 401, message: '未登录' });
          return;
        }
        const body = res.data || {};
        if (body.code === 0) {
          resolve(body.data);
        } else {
          if (!options.silent) {
            wx.showToast({ title: body.message || '请求失败', icon: 'none' });
          }
          reject(body);
        }
      },
      fail(err) {
        if (!options.silent) {
          wx.showToast({ title: '网络异常，请检查网关是否启动', icon: 'none' });
        }
        reject(err);
      }
    });
  });
}

const get = (url, data, silent) => request({ url, data, method: 'GET', silent });
const post = (url, data, silent) => request({ url, data, method: 'POST', silent });
const put = (url, data, silent) => request({ url, data, method: 'PUT', silent });

module.exports = { request, get, post, put };
