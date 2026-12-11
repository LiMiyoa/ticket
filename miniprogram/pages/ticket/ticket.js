const { get, post } = require('../../utils/request');
const { formatDateTime } = require('../../utils/util');

Page({
  data: {
    order: null,
    qrBase64: '',
    loading: true,
    canceling: false
  },

  onLoad(options) {
    this.orderId = options.id;
    this.load();
  },

  load() {
    return get('/api/order/' + this.orderId, {}, true)
      .then((order) => {
        this.setData({
          order: Object.assign({}, order, {
            startText: formatDateTime(order.activityStartTime),
            endText: formatDateTime(order.activityEndTime)
          }),
          loading: false
        });
        if (order.status === 'PENDING_CHECKIN') {
          this.loadQrCode();
        }
      })
      .catch(() => this.setData({ loading: false }));
  },

  loadQrCode() {
    get('/api/order/' + this.orderId + '/ticket/qrcode', {}, true)
      .then((data) => this.setData({ qrBase64: data.qrBase64 }))
      .catch(() => {});
  },

  preview() {
    if (!this.data.qrBase64) {
      return;
    }
    wx.previewImage({ urls: [this.data.qrBase64] });
  },

  cancel() {
    if (this.data.canceling) {
      return;
    }
    wx.showModal({
      title: '取消报名',
      content: '取消后名额与 5 分诚信保证金将立即返还，确认取消？',
      success: (res) => {
        if (!res.confirm) {
          return;
        }
        this.setData({ canceling: true });
        post('/api/order/' + this.orderId + '/cancel', {})
          .then(() => {
            wx.showToast({ title: '已取消' });
            this.load();
          })
          .catch(() => {})
          .then(() => this.setData({ canceling: false }));
      }
    });
  }
});
