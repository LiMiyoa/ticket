const { post } = require('../../utils/request');

const normalizeCode = (value) => (value || '').replace(/\s+/g, '').toUpperCase();

Page({
  data: {
    ticketCode: '',
    submitting: false,
    result: null
  },

  onInput(e) {
    this.setData({ ticketCode: normalizeCode(e.detail.value) });
  },

  scan() {
    wx.scanCode({
      onlyFromCamera: false,
      scanType: ['qrCode'],
      success: (res) => {
        this.setData({ ticketCode: normalizeCode(res.result) }, () => this.submit());
      }
    });
  },

  submit() {
    const code = normalizeCode(this.data.ticketCode);
    if (!code) {
      wx.showToast({ title: '请输入或扫描票号', icon: 'none' });
      return;
    }
    if (code !== this.data.ticketCode) {
      this.setData({ ticketCode: code });
    }
    if (this.data.submitting) {
      return;
    }
    this.setData({ submitting: true, result: null });
    post('/api/order/verify', { ticketCode: code })
      .then((data) => {
        this.setData({ result: Object.assign({}, data, { success: true }) });
        wx.showToast({ title: '核销成功' });
      })
      .catch((err) => {
        this.setData({
          result: { success: false, message: (err && err.message) || '核销失败' }
        });
      })
      .then(() => this.setData({ submitting: false }));
  }
});
