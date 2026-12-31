<template>
  <div class="page-container chat-page">
    <div class="chat-shell page-card">
      <div class="chat-head">
        <div class="chat-title">
          <span class="ai-orb"><el-icon><MagicStick /></el-icon></span>
          <div>
            <h2>AI 智能导购 / 客服</h2>
            <p>商品与规则知识库检索增强 · 订单 / 物流 / 取消订单真实工具调用</p>
          </div>
        </div>
        <div class="chat-actions">
          <span v-if="sessionId" class="session-chip">会话 {{ sessionId.slice(0, 8) }}…</span>
          <el-tooltip content="关闭后不再检索知识库，商品/规则问题会固定回答“知识库中暂无相关信息”" placement="bottom">
            <label class="retrieval-toggle">
              <span>知识库检索</span>
              <el-switch v-model="retrievalEnabled" :disabled="sending" />
            </label>
          </el-tooltip>
          <el-button size="small" plain :icon="Clock" :disabled="sending" @click="openHistory">历史</el-button>
          <el-button size="small" type="primary" plain :disabled="sending" @click="newSession">新对话</el-button>
        </div>
      </div>

      <div v-if="!retrievalEnabled" class="off-banner">
        知识库检索已关闭：涉及商品或规则的问题将直接回答“知识库中暂无相关信息”，订单工具仍可使用。
      </div>

      <div ref="messagesEl" class="chat-messages">
        <div v-if="messages.length === 0" class="chat-welcome">
          <div class="welcome-orb"><el-icon><ChatDotRound /></el-icon></div>
          <h3>你好，我是云选商城的 AI 导购与客服</h3>
          <p>可以问我商品功效、退换货规则，也可以查订单、查物流、取消订单。所有回答都会标注来源。</p>
          <div class="suggestions">
            <button v-for="s in suggestions" :key="s" @click="sendMessage(s)">
              <el-icon><Promotion /></el-icon>
              <span>{{ s }}</span>
            </button>
          </div>
        </div>

        <template v-for="(msg, idx) in messages" :key="idx">
          <div v-if="msg.role === 'user'" class="msg-row user">
            <div class="avatar user-avatar">{{ userInitial }}</div>
            <div class="bubble user-bubble">{{ msg.content }}</div>
          </div>
          <div v-else class="msg-row assistant">
            <div class="avatar ai-avatar"><el-icon><MagicStick /></el-icon></div>
            <div class="assistant-main">
              <div class="bubble ai-bubble">
                <div v-if="msg.content" class="bubble-content" v-html="renderRich(msg.content)"></div>
                <span v-if="msg.streaming" class="typing" :class="{ 'has-content': !!msg.content }"></span>
                <div v-if="msg.streaming && !msg.content" class="thinking">正在检索知识库并组织回答…</div>
                <div v-if="msg.error" class="msg-error"><el-icon><WarningFilled /></el-icon>{{ msg.error }}</div>
              </div>
                <div v-if="(msg.tools && msg.tools.length) || (msg.sources && msg.sources.length)" class="msg-meta">
                  <div v-if="msg.tools && msg.tools.length" class="tool-row">
                    <span class="meta-label">已调用工具</span>
                    <el-tag v-for="tool in msg.tools" :key="tool" size="small" effect="plain" round>
                      {{ tool }}
                    </el-tag>
                  </div>
                  <div v-if="displaySources(msg).length" class="source-row">
                    <span class="meta-label">参考来源</span>
                    <span v-for="(src, si) in displaySources(msg).slice(0, 6)" :key="si" class="source-chip" :class="src.domain">
                      <el-icon v-if="src.domain === 'product'"><Goods /></el-icon>
                      <el-icon v-else-if="src.domain === 'rule'"><Document /></el-icon>
                      <el-icon v-else><Tools /></el-icon>
                      {{ sourceLabel(src) }}
                    </span>
                    <span v-if="displaySources(msg).length > 6" class="more-sources">+{{ displaySources(msg).length - 6 }}</span>
                  </div>
                </div>
            </div>
          </div>
        </template>
      </div>

      <div class="chat-input-area">
        <el-input
          v-model="input"
          type="textarea"
          :autosize="{ minRows: 1, maxRows: 4 }"
          resize="none"
          maxlength="500"
          placeholder="输入问题，Enter 发送，Shift + Enter 换行"
          :disabled="sending"
          @keydown="onKeydown"
        />
        <el-button type="primary" class="send-btn" :loading="sending" :disabled="!input.trim()" @click="sendMessage()">
          <el-icon v-if="!sending"><Promotion /></el-icon>
          <span>{{ sending ? '回答中' : '发送' }}</span>
        </el-button>
      </div>
      <div class="chat-foot-tip">
        AI 回答基于知识库检索与真实业务工具，模拟支付环境；涉及订单状态时以工具返回为准。
      </div>
    </div>

    <el-dialog v-model="historyVisible" title="历史会话" width="540px" class="history-dialog">
      <div v-loading="sessionsLoading" class="history-body">
        <div v-if="!sessionsLoading && sessions.length === 0" class="history-empty">
          <div class="icon">💬</div>
          <p>暂无历史会话，先去和 AI 导购聊聊吧</p>
        </div>
        <div v-else class="history-list">
          <div class="history-tip muted">最近 20 个会话 · 点击任意会话加载完整对话与来源</div>
          <button
            v-for="item in sessions"
            :key="item.id"
            type="button"
            class="history-item"
            :class="{ active: item.id === sessionId }"
            @click="selectSession(item)"
          >
            <span class="history-avatar"><el-icon><ChatDotRound /></el-icon></span>
            <span class="history-main">
              <strong>{{ item.title || '新对话' }}</strong>
              <span class="muted">
                {{ formatTime(item.lastMessageTime || item.createTime) }} · {{ item.messageCount || 0 }} 条消息
              </span>
            </span>
            <span class="history-side">
              <el-tag v-if="item.id === sessionId" size="small" type="success" effect="plain" round>当前</el-tag>
              <span class="history-id">{{ item.id.slice(0, 8) }}…</span>
            </span>
          </button>
        </div>
      </div>
      <template #footer>
        <el-button @click="historyVisible = false">关闭</el-button>
        <el-button type="primary" plain :disabled="sending" @click="newSession">开启新对话</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Clock } from '@element-plus/icons-vue'
import { userHttp } from '../../api/http'
import { auth } from '../../stores/auth'
import { formatTime, renderRich, sourceLabel } from '../../utils/format'

const suggestions = [
  '帮我查一下订单 20250101001 的状态',
  '这款面霜敏感肌能用吗',
  '拆封后还能退吗',
  '帮我取消订单 20250101002，我不想要了'
]

const messages = ref([])
const input = ref('')
const sending = ref(false)
const retrievalEnabled = ref(true)
const sessionId = ref('')
const messagesEl = ref(null)
const historyVisible = ref(false)
const sessionsLoading = ref(false)
const sessions = ref([])

const userInitial = computed(() => {
  const info = auth.userInfo || {}
  return (info.name || 'U').slice(0, 1).toUpperCase()
})
const storageKey = computed(() => `mall_chat_session_${(auth.userInfo && auth.userInfo.id) || 'u'}`)

function scrollToBottom() {
  nextTick(() => {
    if (messagesEl.value) messagesEl.value.scrollTop = messagesEl.value.scrollHeight
  })
}

/**
 * 纯订单查询/取消工具的回答只展示工具来源，避免展示未实际使用的检索上下文
 */
function displaySources(msg) {
  const list = msg.sources || []
  const tools = msg.tools || []
  const orderTool = tools.some((t) => t === 'queryOrder' || t === 'cancelOrder')
  if (orderTool) {
    const toolSources = list.filter((s) => s.domain === 'tool')
    if (toolSources.length) return toolSources
  }
  return list
}

async function loadHistory(silent = false) {
  if (!sessionId.value) return false
  try {
    const list = await userHttp.get('/user/chat/history', { params: { sessionId: sessionId.value } })
    messages.value = (list || []).map((m) => ({
      role: m.role,
      content: m.content || '',
      sources: m.sources || [],
      tools: (m.sources || []).filter((s) => s.domain === 'tool').map((s) => s.toolName || s.sourceId),
      streaming: false,
      error: ''
    }))
    scrollToBottom()
    return true
  } catch (e) {
    if (!silent) ElMessage.error(e.message)
    const msg = e.message || ''
    if (msg.includes('不存在') || msg.includes('无权') || msg.includes('不能为空')) {
      sessionId.value = ''
      localStorage.removeItem(storageKey.value)
      messages.value = []
    }
    return false
  }
}

async function openHistory() {
  historyVisible.value = true
  sessionsLoading.value = true
  try {
    const list = await userHttp.get('/user/chat/sessions')
    sessions.value = list || []
  } catch (e) {
    sessions.value = []
    ElMessage.error(e.message || '加载历史会话失败')
  } finally {
    sessionsLoading.value = false
  }
}

async function selectSession(item) {
  sessionId.value = item.id
  localStorage.setItem(storageKey.value, item.id)
  historyVisible.value = false
  await loadHistory()
}

function newSession() {
  if (sending.value) return
  sessionId.value = ''
  localStorage.removeItem(storageKey.value)
  messages.value = []
  input.value = ''
  historyVisible.value = false
}

function onKeydown(e) {
  if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) {
    e.preventDefault()
    sendMessage()
  }
}

function handleSseFrame(frame, assistant) {
  const lines = frame.split('\n')
  let eventName = 'message'
  const dataLines = []
  for (const line of lines) {
    if (line.startsWith('event:')) eventName = line.slice(6).trim()
    else if (line.startsWith('data:')) dataLines.push(line.slice(5).trimStart())
  }
  if (!dataLines.length) return
  let payload
  try {
    payload = JSON.parse(dataLines.join('\n'))
  } catch (e) {
    return
  }
  if (eventName === 'session') {
    sessionId.value = payload.sessionId || ''
    if (sessionId.value) localStorage.setItem(storageKey.value, sessionId.value)
  } else if (eventName === 'sources') {
    assistant.sources = payload.sources || []
    assistant.tools = payload.tools || []
  } else if (eventName === 'delta') {
    assistant.content += payload.content || ''
    scrollToBottom()
  } else if (eventName === 'done') {
    assistant.streaming = false
  } else if (eventName === 'error') {
    assistant.error = payload.message || '对话失败，请稍后重试'
    assistant.streaming = false
  }
}

async function sendMessage(preset) {
  const text = (typeof preset === 'string' ? preset : input.value).trim()
  if (!text || sending.value) return
  input.value = ''
  messages.value.push({ role: 'user', content: text })
  const assistant = {
    role: 'assistant',
    content: '',
    sources: [],
    tools: [],
    streaming: true,
    error: ''
  }
  messages.value.push(assistant)
  sending.value = true
  scrollToBottom()

  try {
    const response = await fetch('/user/chat/stream', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        authentication: auth.userToken
      },
      body: JSON.stringify({
        sessionId: sessionId.value || null,
        message: text,
        retrievalEnabled: retrievalEnabled.value
      })
    })
    if (!response.ok) {
      if (response.status === 401) throw new Error('登录已过期，请重新登录')
      let detail = ''
      try {
        const txt = await response.text()
        const json = JSON.parse(txt)
        detail = json.msg || json.message || ''
      } catch (e) {
        // ignore
      }
      throw new Error(detail || `请求失败（HTTP ${response.status}）`)
    }
    if (!response.body) throw new Error('当前浏览器不支持流式响应')
    const reader = response.body.getReader()
    const decoder = new TextDecoder('utf-8')
    let buffer = ''
    // eslint-disable-next-line no-constant-condition
    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true }).replace(/\r\n/g, '\n')
      let idx
      while ((idx = buffer.indexOf('\n\n')) >= 0) {
        const frame = buffer.slice(0, idx)
        buffer = buffer.slice(idx + 2)
        if (frame.trim()) handleSseFrame(frame, assistant)
      }
    }
    if (buffer.trim()) handleSseFrame(buffer, assistant)
    assistant.streaming = false
  } catch (e) {
    assistant.error = e.message || '网络异常，请稍后重试'
    assistant.streaming = false
  } finally {
    sending.value = false
    scrollToBottom()
  }
}

onMounted(() => {
  sessionId.value = localStorage.getItem(storageKey.value) || ''
  if (sessionId.value) {
    loadHistory(true)
  }
})
</script>

<style scoped>
.chat-page {
  padding-top: 22px;
}
.chat-shell {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  height: calc(100vh - 180px);
  min-height: 600px;
  max-height: 900px;
}
.chat-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 16px 20px;
  border-bottom: 1px solid var(--line);
  background: linear-gradient(110deg, #fffaf6, #f5fbfa);
  flex-wrap: wrap;
}
.chat-title {
  display: flex;
  align-items: center;
  gap: 12px;
}
.ai-orb {
  width: 42px;
  height: 42px;
  border-radius: 13px;
  display: grid;
  place-items: center;
  background: linear-gradient(135deg, #ff7a45, #f2541b);
  color: #fff;
  font-size: 20px;
  box-shadow: 0 10px 22px rgba(255, 107, 53, 0.3);
}
.chat-title h2 {
  margin: 0;
  font-size: 17px;
}
.chat-title p {
  margin: 3px 0 0;
  font-size: 12px;
  color: #7c8595;
}
.chat-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.session-chip {
  font-size: 11.5px;
  color: #6b7280;
  background: #eef1f5;
  padding: 4px 8px;
  border-radius: 7px;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}
.retrieval-toggle {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  font-size: 12.5px;
  color: #4b5563;
  cursor: pointer;
  padding: 4px 8px;
  border-radius: 9px;
  background: #fff;
  border: 1px solid #eef0f4;
}
.off-banner {
  background: #fff7ed;
  color: #c2410c;
  font-size: 12.5px;
  padding: 8px 20px;
  border-bottom: 1px solid #ffedd5;
}
.chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 22px 22px 10px;
  display: flex;
  flex-direction: column;
  gap: 18px;
  background: #fdfdfe;
}
.chat-welcome {
  margin: auto;
  text-align: center;
  max-width: 600px;
  padding: 20px 10px 30px;
}
.welcome-orb {
  width: 58px;
  height: 58px;
  margin: 0 auto 14px;
  border-radius: 18px;
  display: grid;
  place-items: center;
  background: linear-gradient(135deg, #fff1ea, #ffe0d1);
  color: var(--brand-dark);
  font-size: 28px;
}
.chat-welcome h3 {
  margin: 0 0 8px;
  font-size: 20px;
}
.chat-welcome p {
  margin: 0 auto 20px;
  color: #7c8595;
  font-size: 13.5px;
  line-height: 1.75;
}
.suggestions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}
@media (max-width: 620px) {
  .suggestions {
    grid-template-columns: 1fr;
  }
}
.suggestions button {
  display: flex;
  align-items: center;
  gap: 8px;
  text-align: left;
  padding: 11px 13px;
  border-radius: 12px;
  border: 1px solid #eceff3;
  background: #fff;
  color: #374151;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.18s;
}
.suggestions button:hover {
  border-color: #ffc4a8;
  background: var(--brand-soft);
  color: var(--brand-dark);
  transform: translateY(-1px);
}
.msg-row {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  max-width: 100%;
}
.msg-row.user {
  flex-direction: row-reverse;
}
.avatar {
  width: 34px;
  height: 34px;
  border-radius: 11px;
  display: grid;
  place-items: center;
  font-size: 13px;
  font-weight: 700;
  flex-shrink: 0;
}
.ai-avatar {
  background: linear-gradient(135deg, #ff7a45, #f2541b);
  color: #fff;
}
.user-avatar {
  background: #1f2937;
  color: #fff;
}
.bubble {
  padding: 11px 14px;
  border-radius: 14px;
  font-size: 14px;
  line-height: 1.78;
  word-break: break-word;
}
.user-bubble {
  background: #1f2937;
  color: #fff;
  border-top-right-radius: 4px;
  max-width: 78%;
  white-space: pre-wrap;
}
.assistant-main {
  min-width: 0;
  max-width: 86%;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
@media (max-width: 640px) {
  .assistant-main {
    max-width: calc(100% - 44px);
  }
  .user-bubble {
    max-width: 82%;
  }
}
.ai-bubble {
  background: #f5f7fa;
  color: #1f2937;
  border-top-left-radius: 4px;
  border: 1px solid #eef1f5;
}
.bubble-content {
  white-space: pre-wrap;
}
.bubble-content :deep(strong) {
  font-weight: 700;
  color: #111827;
}
.bubble-content :deep(code) {
  background: #e9edf3;
  border-radius: 5px;
  padding: 1px 5px;
  font-size: 0.92em;
}
.typing {
  display: inline-block;
  width: 7px;
  height: 15px;
  background: var(--brand);
  margin-left: 3px;
  vertical-align: -2px;
  border-radius: 1px;
  animation: blink 0.9s infinite;
}
.typing.has-content {
  margin-left: 2px;
}
@keyframes blink {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.15;
  }
}
.thinking {
  color: #8b93a1;
  font-size: 13px;
}
.msg-error {
  display: flex;
  align-items: center;
  gap: 6px;
  color: #dc2626;
  font-size: 13px;
  margin-top: 4px;
}
.msg-meta {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.tool-row,
.source-row {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.meta-label {
  font-size: 11.5px;
  color: #9ca3af;
  flex-shrink: 0;
}
.source-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 11.5px;
  padding: 3px 8px;
  border-radius: 7px;
  background: #fff;
  border: 1px solid #e9edf3;
  color: #4b5563;
}
.source-chip.product {
  color: #b45309;
  background: #fffbeb;
  border-color: #fde8c4;
}
.source-chip.rule {
  color: #0f766e;
  background: #f0fbf9;
  border-color: #cdeee9;
}
.source-chip.tool {
  color: #4338ca;
  background: #eef2ff;
  border-color: #dbe2ff;
}
.more-sources {
  font-size: 11.5px;
  color: #9ca3af;
}
.chat-input-area {
  display: flex;
  align-items: flex-end;
  gap: 10px;
  padding: 14px 20px 8px;
  border-top: 1px solid var(--line);
  background: #fff;
}
.chat-input-area :deep(.el-textarea__inner) {
  border-radius: 12px;
  padding: 10px 12px;
  font-size: 14px;
  box-shadow: none;
  background: #f7f8fa;
}
.send-btn {
  height: 40px;
  padding: 0 20px;
  border-radius: 11px;
  font-weight: 600;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  gap: 5px;
}
.chat-foot-tip {
  padding: 2px 20px 10px;
  font-size: 11.5px;
  color: #9ca3af;
  background: #fff;
  text-align: center;
}
.history-body {
  min-height: 160px;
  max-height: 56vh;
  overflow-y: auto;
}
.history-empty {
  padding: 36px 10px;
  text-align: center;
  color: #8b93a1;
}
.history-empty .icon {
  font-size: 36px;
  margin-bottom: 8px;
}
.history-empty p {
  margin: 0;
  font-size: 13px;
}
.history-tip {
  font-size: 11.5px;
  margin-bottom: 10px;
}
.history-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.history-item {
  display: flex;
  align-items: center;
  gap: 11px;
  width: 100%;
  text-align: left;
  padding: 11px 12px;
  border: 1px solid #eef0f4;
  border-radius: 12px;
  background: #fff;
  cursor: pointer;
  transition: all 0.16s;
}
.history-item:hover {
  border-color: #ffc4a8;
  background: #fff9f5;
}
.history-item.active {
  border-color: var(--brand);
  background: var(--brand-soft);
}
.history-avatar {
  width: 34px;
  height: 34px;
  border-radius: 10px;
  display: grid;
  place-items: center;
  background: #fff1ea;
  color: var(--brand-dark);
  flex-shrink: 0;
}
.history-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.history-main strong {
  font-size: 13.5px;
  color: #1f2937;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.history-main .muted {
  font-size: 11.5px;
}
.history-side {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 4px;
  flex-shrink: 0;
}
.history-id {
  font-size: 10.5px;
  color: #a0a8b5;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}
</style>
