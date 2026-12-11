const { get } = require('../../utils/request');
const { formatDateTime } = require('../../utils/util');

const TABS = [
  { code: '', label: '全部' },
  { code: 'PENDING_CHECKIN', label: '待核销' },
  { code: 'CHECKED_IN', label: '已核销' },
  { code: 'CANCELLED', label: '已取消' },
  { code: 'NO_SHOW', label: '已爽约' }
];

Page({
  data: {
    tabs: TABS,
    active: '',
    list: [],
    loading: false
  },

  onShow() {
    this.load();
  },

  onPullDownRefresh() {
    this.load().then(() => wx.stopPullDownRefresh());
  },

  switchTab(e) {
    this.setData({ active: e.currentTarget.dataset.code }, () => this.load());
  },

  load() {
    this.setData({ loading: true });
    const params = { page: 1, size: 50 };
    if (this.data.active) {
      params.status = this.data.active;
    }
    return get('/api/order/my', params, true)
      .then((res) => {
        const list = (res.records || []).map((item) => Object.assign({}, item, {
          startText: formatDateTime(item.activityStartTime),
          tagClass: item.status === 'PENDING_CHECKIN' ? 'tag-blue'
            : item.status === 'CHECKED_IN' ? 'tag-green'
              : item.status === 'NO_SHOW' ? 'tag-red' : 'tag-gray'
        }));
        this.setData({ list, loading: false });
      })
      .catch(() => this.setData({ loading: false }));
  },

  goTicket(e) {
    wx.navigateTo({ url: '/pages/ticket/ticket?id=' + e.currentTarget.dataset.id });
  }
});
