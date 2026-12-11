const { get, post } = require('../../utils/request');
const { formatDate, formatTime } = require('../../utils/util');

const CATEGORIES = ['讲座', '文艺', '体育', '志愿', '竞赛'];
const NOW = new Date();
const DEFAULT_DATE = `${NOW.getFullYear()}-${NOW.getMonth() + 1 < 10 ? '0' : ''}${NOW.getMonth() + 1}-${NOW.getDate() < 10 ? '0' : ''}${NOW.getDate()}`;

Page({
  data: {
    categories: CATEGORIES,
    categoryIndex: 0,
    title: '',
    location: '',
    startDate: DEFAULT_DATE,
    startTime: '19:00',
    endDate: DEFAULT_DATE,
    endTime: '21:00',
    capacity: '50',
    hot: false,
    minCredit: '0',
    description: '',
    submitting: false,
    mine: []
  },

  onShow() {
    this.loadMine();
  },

  loadMine() {
    get('/api/activity/mine', { page: 1, size: 20 }, true)
      .then((res) => {
        const mine = (res.records || []).map((a) => Object.assign({}, a, {
          timeText: formatDate(a.startTime) + ' ' + formatTime(a.startTime)
        }));
        this.setData({ mine });
      })
      .catch(() => {});
  },

  onInput(e) {
    this.setData({ [e.currentTarget.dataset.field]: e.detail.value });
  },

  onCategory(e) {
    this.setData({ categoryIndex: Number(e.detail.value) });
  },

  onSwitch(e) {
    this.setData({ hot: e.detail.value });
  },

  onDate(e) {
    this.setData({ [e.currentTarget.dataset.field]: e.detail.value });
  },

  buildPayload() {
    const d = this.data;
    if (!d.title || !d.location) {
      wx.showToast({ title: '请填写标题和地点', icon: 'none' });
      return null;
    }
    const capacity = Number(d.capacity);
    if (!capacity || capacity < 1) {
      wx.showToast({ title: '名额至少为 1', icon: 'none' });
      return null;
    }
    return {
      title: d.title,
      category: CATEGORIES[d.categoryIndex],
      location: d.location,
      startTime: d.startDate + ' ' + d.startTime + ':00',
      endTime: d.endDate + ' ' + d.endTime + ':00',
      capacity,
      hot: d.hot,
      minCredit: Number(d.minCredit) || 0,
      description: d.description
    };
  },

  submit() {
    const payload = this.buildPayload();
    if (!payload || this.data.submitting) {
      return;
    }
    this.setData({ submitting: true });
    post('/api/activity', payload)
      .then((id) => post('/api/activity/' + id + '/submit', {}).then(() => id))
      .then(() => {
        wx.showToast({ title: '已提交审核' });
        this.setData({ title: '', location: '', description: '' });
        this.loadMine();
      })
      .catch(() => {})
      .then(() => this.setData({ submitting: false }));
  },

  /** 草稿/驳回的活动重新提交审核 */
  submitAudit(e) {
    const id = e.currentTarget.dataset.id;
    post('/api/activity/' + id + '/submit', {})
      .then(() => {
        wx.showToast({ title: '已提交审核' });
        this.loadMine();
      })
      .catch(() => {});
  }
});
