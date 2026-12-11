const { get, post } = require('../../utils/request');
const { formatDateTime } = require('../../utils/util');

Page({
  data: {
    list: [],
    page: 1,
    size: 20,
    total: 0,
    loading: false,
    finished: false
  },

  onShow() {
    this.refresh();
  },

  onPullDownRefresh() {
    this.refresh().then(() => wx.stopPullDownRefresh());
  },

  onReachBottom() {
    this.loadMore();
  },

  refresh() {
    this.setData({ page: 1, list: [], finished: false });
    return this.load();
  },

  loadMore() {
    if (this.data.finished || this.data.loading) {
      return;
    }
    this.setData({ page: this.data.page + 1 });
    this.load();
  },

  load() {
    if (this.data.loading) {
      return Promise.resolve();
    }
    this.setData({ loading: true });
    return get('/api/activity/audit/list', { page: this.data.page, size: this.data.size }, true)
      .then((res) => {
        const records = (res.records || []).map((item) => Object.assign({}, item, {
          startText: formatDateTime(item.startTime)
        }));
        const list = this.data.page === 1 ? records : this.data.list.concat(records);
        this.setData({
          list,
          total: res.total,
          loading: false,
          finished: list.length >= Number(res.total)
        });
      })
      .catch((err) => {
        this.setData({ loading: false });
        if (err && (err.code === 403 || err.code === 401)) {
          wx.showToast({ title: '仅管理员可审核活动', icon: 'none' });
        }
      });
  },

  pass(e) {
    const id = e.currentTarget.dataset.id;
    wx.showModal({
      title: '通过审核',
      content: '审核通过后活动立即发布到首页，确认吗？',
      success: (res) => {
        if (res.confirm) {
          this.audit(id, true, '');
        }
      }
    });
  },

  reject(e) {
    const id = e.currentTarget.dataset.id;
    wx.showModal({
      title: '驳回活动',
      editable: true,
      placeholderText: '填写驳回原因（默认：内容不符合发布规范）',
      success: (res) => {
        if (res.confirm) {
          this.audit(id, false, (res.content || '').trim());
        }
      }
    });
  },

  audit(id, pass, remark) {
    let url = '/api/activity/' + id + '/audit?pass=' + pass;
    if (remark) {
      url += '&remark=' + encodeURIComponent(remark);
    }
    post(url, {})
      .then(() => {
        wx.showToast({ title: pass ? '已通过并发布' : '已驳回' });
        const list = this.data.list.filter((item) => String(item.id) !== String(id));
        this.setData({
          list,
          total: Math.max(0, Number(this.data.total) - 1),
          finished: list.length >= Math.max(0, Number(this.data.total) - 1)
        });
      })
      .catch(() => {});
  }
});
