/** 时间与文本工具 */

function pad(n) {
  return n < 10 ? '0' + n : '' + n;
}

/** 2025-11-01 19:00:00 */
function formatDateTime(value) {
  if (!value) return '';
  const str = String(value).replace('T', ' ').replace(/-/g, '/');
  const d = new Date(str);
  if (isNaN(d.getTime())) return String(value);
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

function formatDate(value) {
  return formatDateTime(value).slice(0, 10);
}

function formatTime(value) {
  return formatDateTime(value).slice(11, 16);
}

/** 距离活动开始还有多久 */
function countdownText(startTime) {
  if (!startTime) return '';
  const start = new Date(String(startTime).replace(/-/g, '/').replace('T', ' ')).getTime();
  const diff = start - Date.now();
  if (diff <= 0) return '已开始';
  const hours = Math.floor(diff / 3600000);
  if (hours < 1) return Math.ceil(diff / 60000) + ' 分钟后开始';
  if (hours < 24) return hours + ' 小时后开始';
  return Math.floor(hours / 24) + ' 天后开始';
}

function statusClass(status) {
  switch (status) {
    case 'PENDING_CHECKIN': return 'tag-blue';
    case 'CHECKED_IN': return 'tag-green';
    case 'CANCELLED': return 'tag-gray';
    case 'NO_SHOW': return 'tag-red';
    default: return 'tag-gray';
  }
}

module.exports = { formatDateTime, formatDate, formatTime, countdownText, statusClass, pad };
