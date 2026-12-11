const { get } = require('../../utils/request');
const { formatDateTime } = require('../../utils/util');

const BIZ_TEXT = {
  INIT: '初始诚信分',
  ENROLL: '报名扣除保证金',
  CANCEL_REFUND: '取消报名返还',
  CHECKIN_REFUND: '现场核销返还',
  NO_SHOW_PENALTY: '爽约扣罚'
};

Page({
  data: {
    account: null,
    logs: [],
    rules: [],
    loading: true
  },

  onShow() {
    this.load();
  },

  onPullDownRefresh() {
    this.load().then(() => wx.stopPullDownRefresh());
  },

  load() {
    this.setData({ loading: true });
    const tasks = [
      get('/api/credit/my', {}, true).then((account) => this.setData({ account })),
      get('/api/credit/logs', { page: 1, size: 20 }, true).then((res) => {
        const logs = (res.records || []).map((log) => Object.assign({}, log, {
          timeText: formatDateTime(log.createTime),
          bizText: BIZ_TEXT[log.bizType] || log.bizType,
          amountText: (log.changeAmount > 0 ? '+' : '') + log.changeAmount,
          positive: log.changeAmount > 0
        }));
        this.setData({ logs });
      }),
      get('/api/credit/rules', {}, true).then((rules) => this.setData({ rules })).catch(() => {})
    ];
    return Promise.all(tasks)
      .catch(() => {})
      .then(() => this.setData({ loading: false }));
  }
});
