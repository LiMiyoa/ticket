const app = getApp();

Page({
  data: {
    username: '',
    password: '',
    loading: false,
    demoAccounts: [
      { username: 'student', label: '学生 / 观众' },
      { username: 'organizer', label: '主办方' },
      { username: 'checker', label: '检票员' },
      { username: 'admin', label: '管理员' }
    ]
  },

  onInput(e) {
    this.setData({ [e.currentTarget.dataset.field]: e.detail.value });
  },

  fill(e) {
    this.setData({ username: e.currentTarget.dataset.username, password: '123456' });
  },

  wechatLogin() {
    this.setData({ loading: true });
    app.wxLogin(false)
      .then(() => {
        wx.showToast({ title: '登录成功' });
        setTimeout(() => wx.switchTab({ url: '/pages/mine/mine' }), 600);
      })
      .catch(() => {})
      .then(() => this.setData({ loading: false }));
  },

  accountLogin() {
    const { username, password } = this.data;
    if (!username || !password) {
      wx.showToast({ title: '请输入用户名和密码', icon: 'none' });
      return;
    }
    this.setData({ loading: true });
    app.accountLogin(username, password)
      .then(() => {
        wx.showToast({ title: '登录成功' });
        setTimeout(() => wx.switchTab({ url: '/pages/mine/mine' }), 600);
      })
      .catch(() => {})
      .then(() => this.setData({ loading: false }));
  }
});
