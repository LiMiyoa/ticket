const { BASE_URL, TOKEN_KEY, USER_KEY } = require('./utils/config');
const { post, get } = require('./utils/request');

App({
  globalData: {
    baseUrl: BASE_URL,
    userInfo: null
  },

  onLaunch() {
    const cached = wx.getStorageSync(USER_KEY);
    if (cached) {
      this.globalData.userInfo = cached;
    }
    if (!wx.getStorageSync(TOKEN_KEY)) {
      this.wxLogin(true);
    }
  },

  /** 微信静默登录 */
  wxLogin(silent) {
    return new Promise((resolve, reject) => {
      wx.login({
        success: (res) => {
          if (!res.code) {
            reject(new Error('获取微信 code 失败'));
            return;
          }
          post('/api/user/login/wx', { code: res.code }, true)
            .then((data) => {
              this.saveLogin(data);
              resolve(data);
            })
            .catch((err) => {
              if (!silent) {
                wx.showToast({ title: (err && err.message) || '登录失败', icon: 'none' });
              }
              reject(err);
            });
        },
        fail: reject
      });
    });
  },

  /** 账号登录（演示主办方 / 检票员 / 管理员） */
  accountLogin(username, password) {
    return post('/api/user/login/account', { username, password }).then((data) => {
      this.saveLogin(data);
      return data;
    });
  },

  saveLogin(data) {
    wx.setStorageSync(TOKEN_KEY, data.token);
    wx.setStorageSync(USER_KEY, data.user);
    this.globalData.userInfo = data.user;
  },

  logout() {
    wx.removeStorageSync(TOKEN_KEY);
    wx.removeStorageSync(USER_KEY);
    this.globalData.userInfo = null;
  },

  /** 当前用户（含角色），必要时刷新 */
  currentUser() {
    return get('/api/user/me', {}, true)
      .then((user) => {
        wx.setStorageSync(USER_KEY, user);
        this.globalData.userInfo = user;
        return user;
      })
      .catch(() => this.globalData.userInfo);
  },

  hasRole(code) {
    const user = this.globalData.userInfo;
    return !!(user && user.roles && user.roles.indexOf(code) >= 0);
  }
});
