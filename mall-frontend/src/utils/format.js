export function formatMoney(value) {
  const num = Number(value || 0)
  return Number.isFinite(num) ? num.toFixed(2) : '0.00'
}

export function formatTime(value) {
  if (!value) return '-'
  return String(value).replace('T', ' ').slice(0, 16)
}

export function prettySpec(specJson) {
  if (!specJson) return '默认规格'
  try {
    const obj = JSON.parse(specJson)
    if (obj && typeof obj === 'object') {
      return Object.entries(obj)
        .map(([k, v]) => `${k}：${v}`)
        .join(' · ')
    }
  } catch (e) {
    // ignore
  }
  return String(specJson)
}

export const ORDER_STATUS = {
  1: { text: '待支付', type: 'warning' },
  2: { text: '待发货', type: 'primary' },
  3: { text: '已发货', type: 'info' },
  4: { text: '已完成', type: 'success' },
  5: { text: '已取消', type: 'info' }
}

export function orderStatusText(status) {
  return (ORDER_STATUS[status] && ORDER_STATUS[status].text) || '未知'
}

export function orderStatusType(status) {
  return (ORDER_STATUS[status] && ORDER_STATUS[status].type) || 'info'
}

export function payStatusText(status) {
  if (status === 0) return '未支付'
  if (status === 1) return '已支付'
  if (status === 2) return '已退款'
  return '未知'
}

export function escapeHtml(text) {
  return String(text || '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
}

/**
 * 轻量渲染模型输出：转义 HTML 后支持 **加粗** 与 `行内代码`，换行由 CSS pre-wrap 保留
 */
export function renderRich(text) {
  return escapeHtml(text)
    .replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
    .replace(/`([^`]+)`/g, '<code>$1</code>')
}

export function sourceLabel(source) {
  if (!source) return ''
  if (source.domain === 'product') return `商品 SKU ${source.sourceId} · ${source.docTitle || ''}`
  if (source.domain === 'rule') return `规则文档 · ${source.docTitle || source.sourceId}`
  if (source.domain === 'tool') return `业务工具 · ${source.toolName || source.sourceId}`
  return `${source.domain} · ${source.docTitle || source.sourceId || ''}`
}
