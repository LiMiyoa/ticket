const { get } = require('../../utils/request');
const { formatDateTime, countdownText } = require('../../utils/util');

Page({
  data: {
    list: [],
    categories: [],
    category: '',
    keyword: '',
    page: 1,
    size: 10,
    total: 0,
    loading: false,
    finished: false
  },

  onLoad() {
    this.loadCategories();
    this.refresh();
  },

  onPullDownRefresh() {
    this.refresh().then(() => wx.stopPullDownRefresh());
  },

  onReachBottom() {
    this.loadMore();
  },

  loadCategories() {
    get('/api/activity/categories', {}, true)
      .then((list) => this.setData({ categories: list || [] }))
      .catch(() => {});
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
    const params = { page: this.data.page, size: this.data.size };
    if (this.data.keyword) {
      params.keyword = this.data.keyword;
    }
    if (this.data.category) {
      params.category = this.data.category;
    }
    return get('/api/activity/list', params, true)
      .then((res) => {
        const records = (res.records || []).map((item) => Object.assign({}, item, {
          startText: formatDateTime(item.startTime),
          countdown: countdownText(item.startTime)
        }));
        const list = this.data.page === 1 ? records : this.data.list.concat(records);
        this.setData({
          list,
          total: res.total,
          loading: false,
          finished: list.length >= Number(res.total)
        });
      })
      .catch(() => this.setData({ loading: false }));
  },

  onSearchInput(e) {
    this.setData({ keyword: e.detail.value });
  },

  onSearch() {
    this.refresh();
  },

  onCategory(e) {
    const code = e.currentTarget.dataset.code;
    this.setData({ category: this.data.category === code ? '' : code });
    this.refresh();
  },

  goDetail(e) {
    wx.navigateTo({ url: '/pages/detail/detail?id=' + e.currentTarget.dataset.id });
  }
});
