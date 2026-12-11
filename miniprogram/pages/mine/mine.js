const app = getApp();
const { post, get } = require('../../utils/request');

const CERT_TEXT = {
  0: '未认证',
  1: '审核中',
  2: '已认证',
  3: '已驳回'
};

Page({
  data: {
    user: null,
    certText: '未认证',
    isOrganizer: false,
    isChecker: false,
    isAdmin: false,
    showCertify: false,
    realName: '',
    studentNo: '',
    phone: ''
  },

  onShow() {
    app.currentUser().then((user) => {
      const roles = (user && user.roles) || [];
      this.setData({
        user,
        certText: user ? CERT_TEXT[user.certStatus] || '未认证' : '未登录',
        isOrganizer: roles.indexOf('ORGANIZER') >= 0,
        isChecker: roles.indexOf('CHECKER') >= 0,
        isAdmin: roles.indexOf('ADMIN') >= 0
      });
    });
  },

  goOrders() {
    wx.switchTab({ url: '/pages/orders/orders' });
  },

  goCredit() {
    wx.switchTab({ url: '/pages/credit/credit' });
  },

  goPublish() {
    wx.navigateTo({ url: '/pages/publish/publish' });
  },

  goActivityAudit() {
    wx.navigateTo({ url: '/pages/audit/audit' });
  },

  goVerify() {
    wx.navigateTo({ url: '/pages/verify/verify' });
  },

  toggleCertify() {
    this.setData({ showCertify: !this.data.showCertify });
  },

  onInput(e) {
    this.setData({ [e.currentTarget.dataset.field]: e.detail.value });
  },

  submitCertify() {
    const { realName, studentNo, phone } = this.data;
    if (!realName || !studentNo) {
      wx.showToast({ title: '请填写姓名和学号', icon: 'none' });
      return;
    }
    post('/api/user/certify', { realName, studentNo, phone })
      .then(() => {
        wx.showToast({ title: '已提交审核' });
        this.setData({ showCertify: false });
        this.onShow();
      })
      .catch(() => {});
  },

  goLogin() {
    wx.navigateTo({ url: '/pages/login/login' });
  },

  logout() {
    app.logout();
    wx.showToast({ title: '已退出' });
    setTimeout(() => wx.navigateTo({ url: '/pages/login/login' }), 500);
  },

  /** 演示：查看待审核的实名认证（管理员） */
  auditList() {
    get('/api/user/certify/list', { page: 1, size: 20 })
      .then((res) => {
        const list = res.records || [];
        if (list.length === 0) {
          wx.showToast({ title: '暂无待审核记录', icon: 'none' });
          return;
        }
        wx.showActionSheet({
          itemList: list.slice(0, 6).map((u) => u.realName + ' / ' + u.studentNo),
          success: (r) => {
            const target = list[r.tapIndex];
            wx.showModal({
              title: '审核实名认证',
              content: `通过 ${target.realName}（${target.studentNo}）？`,
              success: (m) => {
                if (!m.confirm) return;
                post('/api/user/certify/' + target.id + '/audit?pass=true', {})
                  .then(() => wx.showToast({ title: '已通过' }))
                  .catch(() => {});
              }
            });
          }
        });
      })
      .catch(() => {});
  }
});
