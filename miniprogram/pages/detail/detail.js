const { get, post } = require('../../utils/request');
const { formatDateTime, countdownText } = require('../../utils/util');

Page({
  data: {
    activity: null,
    submitting: false
  },

  onLoad(options) {
    this.activityId = options.id;
    this.load();
  },

  onPullDownRefresh() {
    this.load().then(() => wx.stopPullDownRefresh());
  },

  load() {
    return get('/api/activity/detail/' + this.activityId, {}, true)
      .then((a) => {
        this.setData({
          activity: Object.assign({}, a, {
            startText: formatDateTime(a.startTime),
            endText: formatDateTime(a.endTime),
            countdown: countdownText(a.startTime)
          })
        });
      })
      .catch((err) => {
        wx.showToast({ title: (err && err.message) || '活动不存在', icon: 'none' });
      });
  },

  enroll() {
    if (this.data.submitting) {
      return;
    }
    const user = getApp().globalData.userInfo;
    if (!user) {
      wx.navigateTo({ url: '/pages/login/login' });
      return;
    }
    wx.showModal({
      title: '确认报名',
      content: '报名将扣除 5 分诚信保证金，按时到场核销后全额返还。',
      success: (res) => {
        if (!res.confirm) {
          return;
        }
        this.setData({ submitting: true });
        post('/api/order/enroll', { activityId: this.activityId })
          .then(() => {
            wx.showToast({ title: '报名成功' });
            setTimeout(() => wx.switchTab({ url: '/pages/orders/orders' }), 800);
          })
          .catch(() => {})
          .then(() => this.setData({ submitting: false }));
      }
    });
  }
});
