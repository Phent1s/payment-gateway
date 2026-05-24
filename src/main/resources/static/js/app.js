/* ═══════════════════════════════════════════════════
   Payment Gateway — UI
   ═══════════════════════════════════════════════════ */

const API       = '/api/v1';
const API_KEY   = 'test-api-key-12345';
const HEADERS   = { 'Content-Type': 'application/json', 'X-Api-Key': API_KEY };

/* ── State ─────────────────────────────────────────── */
let currentOp     = 'deposit';
let paymentMethods = [];
let mockCases      = [];
let statusPollId   = null;
let providerTimer  = null;
let pendingDeclineId = null;
let allTxPage      = 0;

/* ══════════════════════════════════════════════════════
   INIT
   ══════════════════════════════════════════════════════ */
document.addEventListener('DOMContentLoaded', async () => {
  setupTabs();
  setupValidation();
  await loadPaymentMethods();
  await loadBanks();
  await loadMockCases();
  loadRecentTx();
  genExternalId();
});

/* ── Tab switching ─────────────────────────────────── */
function setupTabs() {
  document.querySelectorAll('#mainTabs .nav-link').forEach(link => {
    link.addEventListener('click', e => {
      e.preventDefault();
      const tab = link.dataset.tab;
      document.querySelectorAll('#mainTabs .nav-link').forEach(l => l.classList.remove('active'));
      link.classList.add('active');
      ['merchant', 'provider', 'audit'].forEach(t =>
        document.getElementById('tab-' + t).style.display = (t === tab ? '' : 'none'));
      if (tab === 'provider') startProviderRefresh();
      else stopProviderRefresh();
    });
  });
}

/* ══════════════════════════════════════════════════════
   DATA LOADERS
   ══════════════════════════════════════════════════════ */
async function loadPaymentMethods() {
  try {
    const data = await get('/payment-methods');
    paymentMethods = data;
    const sel = document.getElementById('paymentMethodCode');
    sel.innerHTML = data.map(m =>
      `<option value="${m.code}" data-mode="${m.callbackMode}" data-pmtype="${m.paymentMethodType}">
         ${m.displayName}
       </option>`
    ).join('');
    onMethodChange();
  } catch { /* fallback */ }
}

async function loadBanks() {
  try {
    const data = await get('/banks');
    const sel = document.getElementById('bankCode');
    sel.innerHTML = '<option value="">— не вказано —</option>' +
      data.map(b => `<option value="${b.code}">${b.name}</option>`).join('');
  } catch { /* ignore */ }
}

async function loadMockCases() {
  try {
    mockCases = await authGet('/payment-methods/mock-cases');
    const sel = document.getElementById('testCase');
    sel.innerHTML = mockCases.map(c =>
      `<option value="${c.name}" data-timeout="${c.timeout}">${c.label}</option>`
    ).join('');
    updateMockCaseHint();
  } catch { /* ignore */ }
}

/* ══════════════════════════════════════════════════════
   MERCHANT TAB
   ══════════════════════════════════════════════════════ */
function setOp(op) {
  currentOp = op;
  document.getElementById('btnDeposit').className    = op === 'deposit'    ? 'active-deposit'    : '';
  document.getElementById('btnWithdrawal').className = op === 'withdrawal' ? 'active-withdrawal' : '';
  document.getElementById('submitLabel').textContent =
    op === 'deposit' ? 'Відправити депозит' : 'Відправити вивід';
}

function onMethodChange() {
  const sel    = document.getElementById('paymentMethodCode');
  const opt    = sel.selectedOptions[0];
  if (!opt) return;
  const mode   = opt.dataset.mode;
  const pmtype = opt.dataset.pmtype;
  const isMock = mode === 'MOCK_CASE';

  document.getElementById('mockCaseRow').style.display = isMock ? '' : 'none';
  document.getElementById('cardDetails').style.display  = pmtype === 'CARD' ? '' : 'none';
  document.getElementById('bankRow').style.display      = !isMock ? '' : 'none';

  const method = paymentMethods.find(m => m.code === opt.value);
  const hint   = document.getElementById('amountHint');
  if (method && (method.minAmount != null || method.maxAmount != null)) {
    const parts = [];
    if (method.minAmount != null) parts.push(`мін: ${method.minAmount} UAH`);
    if (method.maxAmount != null) parts.push(`макс: ${method.maxAmount} UAH`);
    hint.textContent = parts.join(' · ');
  } else {
    hint.textContent = '';
  }
  clearFieldError('amount');
}

function updateMockCaseHint() {
  const sel = document.getElementById('testCase');
  const opt = sel.selectedOptions[0];
  if (!opt) return;
  const timeout = opt.dataset.timeout === 'true';
  document.getElementById('mockCaseHint').textContent = timeout
    ? '⏳ Транзакція залишиться в PROCESSING — буде закрита реконсиляцією через ~3 хв'
    : '';
}
document.addEventListener('DOMContentLoaded', () => {
  document.getElementById('testCase')?.addEventListener('change', updateMockCaseHint);
});

function genExternalId() {
  const ts = Date.now().toString(36).toUpperCase();
  const rnd = Math.random().toString(36).substring(2, 6).toUpperCase();
  document.getElementById('externalId').value = `ORD-${ts}-${rnd}`;
}

async function submitOperation() {
  if (!validateForm()) return;

  const methodCode = document.getElementById('paymentMethodCode').value;
  const mode = paymentMethods.find(m => m.code === methodCode)?.callbackMode;

  const body = {
    merchantId:        document.getElementById('merchantId').value.trim(),
    externalId:        document.getElementById('externalId').value.trim(),
    amount:            parseFloat(document.getElementById('amount').value),
    currency:          'UAH',
    paymentMethodCode: methodCode,
    cardNumber:        document.getElementById('cardNumber').value.replace(/\s/g, ''),
    cardExpiry:        document.getElementById('cardExpiry').value,
    cardCvv:           document.getElementById('cardCvv').value,
    cardholderName:    document.getElementById('cardholderName').value.trim(),
    bankCode:          document.getElementById('bankCode').value || undefined,
    testCase:          mode === 'MOCK_CASE' ? document.getElementById('testCase').value : undefined,
  };

  Object.keys(body).forEach(k => body[k] === undefined && delete body[k]);

  const endpoint = currentOp === 'deposit' ? '/deposits' : '/withdrawals';
  try {
    const tx = await post(endpoint, body);
    showResult(tx);
    genExternalId();
    if (tx.status === 'PROCESSING') startStatusPoll(tx.id);
    loadRecentTx();
  } catch (err) {
    showAlert('merchantAlert', err.message || 'Помилка запиту', 'error');
  }
}

function showResult(tx) {
  const box = document.getElementById('resultBox');
  box.style.display = '';
  document.getElementById('resultStatus').className = `status-badge badge-${tx.status}`;
  document.getElementById('resultStatus').textContent = tx.status;
  document.getElementById('resultType').className = `type-badge badge-${tx.type}`;
  document.getElementById('resultType').textContent = tx.type;
  document.getElementById('resultTxId').textContent = tx.id;
  document.getElementById('resultProviderTxId').textContent = tx.providerTransactionId || '—';
  document.getElementById('resultAmount').textContent = `${tx.amount} ${tx.currency}`;

  const errRow = document.getElementById('resultErrorRow');
  if (tx.errorCode) {
    errRow.style.display = '';
    document.getElementById('resultError').textContent = `[${tx.errorCode}] ${tx.errorMessage || ''}`;
  } else {
    errRow.style.display = 'none';
  }
  const pulse = document.getElementById('statusPulse');
  pulse.style.display = tx.status === 'PROCESSING' ? 'inline-block' : 'none';
}

function startStatusPoll(txId) {
  stopStatusPoll();
  statusPollId = setInterval(async () => {
    try {
      const tx = await authGet(`/transactions/${txId}`);
      showResult(tx);
      if (tx.status !== 'PROCESSING') {
        stopStatusPoll();
        loadRecentTx();
      }
    } catch { stopStatusPoll(); }
  }, 2000);
}

function stopStatusPoll() {
  if (statusPollId) { clearInterval(statusPollId); statusPollId = null; }
}

async function loadRecentTx() {
  const merchant = document.getElementById('merchantId').value.trim() || 'MERCHANT_001';
  try {
    const data = await authGet(`/transactions?merchantId=${merchant}&size=8`);
    const items = data.content || [];
    const el = document.getElementById('recentTxTable');
    if (!items.length) { el.innerHTML = '<div class="empty-state">Ще немає транзакцій</div>'; return; }
    el.innerHTML = `
      <table class="table tx-table mb-0">
        <thead><tr>
          <th>ID</th><th>Тип</th><th>Сума</th><th>Статус</th><th>Метод</th><th>Час</th>
        </tr></thead>
        <tbody>${items.map(tx => `
          <tr>
            <td class="tx-id-cell">${shortId(tx.id)}
              <span class="copy-btn" onclick="copyToAudit('${tx.id}')" title="Відкрити в аудиті">
                <i class="bi bi-box-arrow-up-right"></i>
              </span>
            </td>
            <td><span class="type-badge badge-${tx.type}">${tx.type}</span></td>
            <td class="amount-cell">${tx.amount} ₴</td>
            <td><span class="status-badge badge-${tx.status}">${tx.status}</span></td>
            <td style="font-size:.75rem;color:#6b7280">${tx.paymentMethodCode || tx.paymentMethod || '—'}</td>
            <td style="font-size:.75rem;color:#6b7280">${fmtTime(tx.updatedAt)}</td>
          </tr>`).join('')}
        </tbody>
      </table>`;
  } catch (e) {
    document.getElementById('recentTxTable').innerHTML = `<div class="empty-state text-danger">${e.message}</div>`;
  }
}

/* ══════════════════════════════════════════════════════
   PROVIDER TAB
   ══════════════════════════════════════════════════════ */
function startProviderRefresh() {
  loadProviderData();
  document.getElementById('refreshDot').classList.remove('off');
  providerTimer = setInterval(loadProviderData, 3000);
}

function stopProviderRefresh() {
  if (providerTimer) { clearInterval(providerTimer); providerTimer = null; }
  const dot = document.getElementById('refreshDot');
  if (dot) dot.classList.add('off');
}

async function loadProviderData() {
  await Promise.all([loadManualPending(), loadAllTx()]);
}

async function loadManualPending() {
  try {
    const data = await authGet('/provider/transactions?status=PROCESSING&size=50');
    const items = (data.content || []).filter(tx => tx.paymentMethodCode === 'manual_test');
    const badge = document.getElementById('manualCount');
    badge.style.display = items.length ? '' : 'none';
    badge.textContent = items.length;

    const el = document.getElementById('manualPendingTable');
    if (!items.length) {
      el.innerHTML = '<div class="empty-state">Немає MANUAL транзакцій, що очікують</div>';
      return;
    }
    el.innerHTML = `
      <table class="table tx-table mb-0">
        <thead><tr><th>ID</th><th>Тип</th><th>Сума</th><th>Мерчант</th><th>Час</th><th>Дії</th></tr></thead>
        <tbody>${items.map(tx => `
          <tr class="manual-row">
            <td class="tx-id-cell">${shortId(tx.id)}</td>
            <td><span class="type-badge badge-${tx.type}">${tx.type}</span></td>
            <td class="amount-cell">${tx.amount} ₴</td>
            <td style="font-size:.78rem">${tx.merchantId}</td>
            <td style="font-size:.75rem;color:#6b7280">${fmtTime(tx.createdAt)}</td>
            <td>
              <div class="action-btns">
                <button class="btn-approve" onclick="approveManual('${tx.id}')">
                  <i class="bi bi-check-lg me-1"></i>Approve
                </button>
                <button class="btn-decline" onclick="openDeclineModal('${tx.id}')">
                  <i class="bi bi-x-lg me-1"></i>Decline
                </button>
              </div>
            </td>
          </tr>`).join('')}
        </tbody>
      </table>`;
  } catch (e) {
    document.getElementById('manualPendingTable').innerHTML =
      `<div class="empty-state text-danger">${e.message}</div>`;
  }
}

async function loadAllTx() {
  const status = document.getElementById('filterStatus').value;
  const url = `/provider/transactions?page=${allTxPage}&size=15${status ? '&status=' + status : ''}`;
  try {
    const data = await authGet(url);
    const items = data.content || [];
    const el = document.getElementById('allTxTable');
    if (!items.length) { el.innerHTML = '<div class="empty-state">Немає транзакцій</div>'; return; }
    el.innerHTML = `
      <table class="table tx-table mb-0">
        <thead><tr><th>ID</th><th>Тип</th><th>Сума</th><th>Статус</th><th>Метод</th><th>Мерчант</th><th>Оновлено</th></tr></thead>
        <tbody>${items.map(tx => `
          <tr>
            <td class="tx-id-cell">${shortId(tx.id)}
              <span class="copy-btn" onclick="copyToAudit('${tx.id}')" title="Аудит">
                <i class="bi bi-clock-history"></i>
              </span>
            </td>
            <td><span class="type-badge badge-${tx.type}">${tx.type}</span></td>
            <td class="amount-cell">${tx.amount} ₴</td>
            <td><span class="status-badge badge-${tx.status}">${tx.status}</span></td>
            <td>
              <span class="mode-badge badge-${tx.paymentMethodCode === 'manual_test' ? 'MANUAL' :
                           tx.paymentMethodCode === 'mock_scenario' ? 'MOCK_CASE' : 'AUTO'}">
                ${tx.paymentMethodCode || '—'}
              </span>
            </td>
            <td style="font-size:.78rem">${tx.merchantId}</td>
            <td style="font-size:.75rem;color:#6b7280">${fmtTime(tx.updatedAt)}</td>
          </tr>`).join('')}
        </tbody>
      </table>`;

    // Pager
    const pager = document.getElementById('allTxPager');
    if (data.totalPages > 1) {
      pager.style.display = 'flex';
      pager.innerHTML = `
        <span>Стор. ${data.number + 1} з ${data.totalPages} (${data.totalElements} записів)</span>
        <div class="d-flex gap-1">
          <button class="btn btn-pg-secondary btn-sm" ${data.first ? 'disabled' : ''} onclick="allTxPage--;loadAllTx()">‹</button>
          <button class="btn btn-pg-secondary btn-sm" ${data.last  ? 'disabled' : ''} onclick="allTxPage++;loadAllTx()">›</button>
        </div>`;
    } else {
      pager.style.display = 'none';
    }
  } catch (e) {
    document.getElementById('allTxTable').innerHTML =
      `<div class="empty-state text-danger">${e.message}</div>`;
  }
}

async function approveManual(txId) {
  try {
    await authPost(`/provider/transactions/${txId}/approve`, {});
    showAlert('providerAlert', 'SUCCESS callback надіслано', 'success');
    loadProviderData();
  } catch (e) {
    showAlert('providerAlert', e.message, 'error');
  }
}

function openDeclineModal(txId) {
  pendingDeclineId = txId;
  new bootstrap.Modal(document.getElementById('declineModal')).show();
}

async function confirmDecline() {
  const errorCode = document.getElementById('declineErrorCode').value;
  bootstrap.Modal.getInstance(document.getElementById('declineModal'))?.hide();
  try {
    await authPost(`/provider/transactions/${pendingDeclineId}/decline`, { errorCode });
    showAlert('providerAlert', `FAILED [${errorCode}] callback надіслано`, 'success');
    loadProviderData();
  } catch (e) {
    showAlert('providerAlert', e.message, 'error');
  }
}

/* ══════════════════════════════════════════════════════
   AUDIT TAB
   ══════════════════════════════════════════════════════ */
function copyToAudit(txId) {
  document.getElementById('auditTxId').value = txId;
  // switch tab
  document.querySelectorAll('#mainTabs .nav-link').forEach(l => {
    l.classList.toggle('active', l.dataset.tab === 'audit');
  });
  ['merchant','provider','audit'].forEach(t =>
    document.getElementById('tab-' + t).style.display = t === 'audit' ? '' : 'none');
  stopProviderRefresh();
  searchAudit();
}

async function searchAudit() {
  const txId = document.getElementById('auditTxId').value.trim();
  if (!txId) { showAlert('auditAlert', 'Введіть Transaction ID', 'info'); return; }

  try {
    const [tx, log] = await Promise.all([
      authGet(`/transactions/${txId}`),
      authGet(`/mock/audit/${txId}`)
    ]);

    document.getElementById('auditResult').style.display = '';
    renderTxInfo(tx);
    renderTimeline(log);
  } catch (e) {
    document.getElementById('auditResult').style.display = 'none';
    showAlert('auditAlert', e.message || 'Транзакцію не знайдено', 'error');
  }
}

function renderTxInfo(tx) {
  const el = document.getElementById('auditTxInfo');
  const fields = [
    ['ID',       `<span class="tx-id-cell" style="font-size:.82rem">${tx.id}</span>`],
    ['Статус',   `<span class="status-badge badge-${tx.status}">${tx.status}</span>`],
    ['Тип',      `<span class="type-badge badge-${tx.type}">${tx.type}</span>`],
    ['Сума',     `<strong>${tx.amount} ${tx.currency}</strong>`],
    ['Метод',    tx.paymentMethodCode || tx.paymentMethod || '—'],
    ['Мерчант',  tx.merchantId],
    ['External', tx.externalId],
    ['Provider TX', tx.providerTransactionId || '—'],
    ['Створено', fmtTime(tx.createdAt)],
    ['Оновлено', fmtTime(tx.updatedAt)],
  ];
  if (tx.errorCode) {
    fields.push(['Помилка', `<span class="text-danger">[${tx.errorCode}] ${tx.errorMessage || ''}</span>`]);
  }
  el.innerHTML = fields.map(([k, v]) => `
    <div class="col-sm-6 col-md-4">
      <div style="font-size:.72rem;color:var(--pg-muted);font-weight:600;text-transform:uppercase;letter-spacing:.4px">${k}</div>
      <div style="font-size:.83rem">${v}</div>
    </div>`).join('');
}

function renderTimeline(events) {
  const el = document.getElementById('auditTimeline');
  if (!events || !events.length) {
    el.innerHTML = '<div class="empty-state">Аудит-записи відсутні</div>';
    return;
  }

  el.innerHTML = events.map(rawJson => {
    let ev;
    try { ev = JSON.parse(rawJson); } catch { return ''; }
    const action  = ev.action || '?';
    const opType  = ev.operation_type ? `<span class="text-muted" style="font-size:.7rem"> (${ev.operation_type})</span>` : '';
    const time    = ev.timestamp ? fmtFullTime(ev.timestamp) : '';

    let detail = '';
    if (ev.old_status && ev.new_status)
      detail += `<div class="timeline-detail">${ev.old_status} → ${ev.new_status}</div>`;
    if (ev.provider_transaction_id)
      detail += `<div class="timeline-detail">provider: ${ev.provider_transaction_id}</div>`;
    if (ev.merchant_id)
      detail += `<div class="timeline-detail">merchant: ${ev.merchant_id} / ${ev.external_id}</div>`;
    if (ev.callback_url)
      detail += `<div class="timeline-detail">callback_url: ${ev.callback_url} (success: ${ev.success})</div>`;
    if (ev.reason)
      detail += `<div class="timeline-detail">reason: ${ev.reason} (timeout: ${ev.timeout_minutes}min)</div>`;

    return `
      <div class="timeline-item">
        <span class="timeline-dot dot-${action}"></span>
        <div class="timeline-time">${time}</div>
        <div class="timeline-action">${action}${opType}</div>
        ${detail}
      </div>`;
  }).join('');
}

/* ══════════════════════════════════════════════════════
   VALIDATION
   ══════════════════════════════════════════════════════ */
const RULES = {
  merchantId:     { re: /^[A-Za-z0-9_-]{3,50}$/,          msg: 'Merchant ID: 3–50 символів (A-Z, 0-9, _, -)' },
  externalId:     { re: /^[A-Za-z0-9_./-]{3,100}$/,        msg: 'External ID: 3–100 символів (A-Z, 0-9, _, -, ., /)' },
  cardNumber:     { re: /^\d{16}$/,                         msg: 'Номер картки: 16 цифр' },
  cardCvv:        { re: /^\d{3,4}$/,                        msg: 'CVV: 3–4 цифри' },
  cardholderName: { re: /^[A-Z]{2,}( [A-Z]{2,})+$/,        msg: "Ім'я латиницею у верхньому регістрі (IVAN PETRENKO)" },
};

function setFieldError(id, msg) {
  const errEl   = document.getElementById('err-' + id);
  const inputEl = document.getElementById(id);
  if (errEl)   errEl.textContent = msg;
  if (inputEl) inputEl.classList.toggle('is-invalid', !!msg);
}

function clearFieldError(id) { setFieldError(id, ''); }

function validateField(id) {
  const rule = RULES[id];
  if (!rule) return true;
  let val = (document.getElementById(id)?.value || '').trim();
  if (id === 'cardNumber') val = val.replace(/\s/g, '');
  if (!val || !rule.re.test(val)) { setFieldError(id, rule.msg); return false; }
  clearFieldError(id);
  return true;
}

function validateAmount() {
  const raw = document.getElementById('amount').value;
  const val = parseFloat(raw);
  if (!raw || isNaN(val) || val <= 0) {
    setFieldError('amount', 'Вкажіть суму більше 0');
    return false;
  }
  const methodCode = document.getElementById('paymentMethodCode').value;
  const method     = paymentMethods.find(m => m.code === methodCode);
  if (method) {
    if (method.minAmount != null && val < method.minAmount) {
      setFieldError('amount', `Мінімальна сума: ${method.minAmount} UAH`);
      return false;
    }
    if (method.maxAmount != null && val > method.maxAmount) {
      setFieldError('amount', `Максимальна сума: ${method.maxAmount} UAH`);
      return false;
    }
  }
  clearFieldError('amount');
  return true;
}

function validateCardExpiry() {
  const val = (document.getElementById('cardExpiry')?.value || '').trim();
  const re  = /^(0[1-9]|1[0-2])\/(\d{2})$/;
  if (!re.test(val)) { setFieldError('cardExpiry', 'Формат MM/YY'); return false; }
  const [, mm, yy] = re.exec(val);
  const now      = new Date();
  const expYear  = 2000 + parseInt(yy, 10);
  const expMonth = parseInt(mm, 10);
  if (expYear < now.getFullYear() ||
      (expYear === now.getFullYear() && expMonth < now.getMonth() + 1)) {
    setFieldError('cardExpiry', 'Картка прострочена');
    return false;
  }
  clearFieldError('cardExpiry');
  return true;
}

function validateForm() {
  let ok = true;
  ok = validateField('merchantId') & ok;
  ok = validateField('externalId') & ok;
  ok = validateAmount()            & ok;
  if (document.getElementById('cardDetails').style.display !== 'none') {
    ok = validateField('cardNumber')     & ok;
    ok = validateCardExpiry()            & ok;
    ok = validateField('cardCvv')        & ok;
    ok = validateField('cardholderName') & ok;
  }
  return !!ok;
}

function setupValidation() {
  ['merchantId', 'externalId'].forEach(id =>
    document.getElementById(id)?.addEventListener('blur', () => validateField(id)));
  document.getElementById('amount')        ?.addEventListener('blur', validateAmount);
  document.getElementById('cardNumber')    ?.addEventListener('blur', () => validateField('cardNumber'));
  document.getElementById('cardExpiry')    ?.addEventListener('blur', validateCardExpiry);
  document.getElementById('cardCvv')       ?.addEventListener('blur', () => validateField('cardCvv'));
  document.getElementById('cardholderName')?.addEventListener('blur', () => validateField('cardholderName'));

  // auto-format: card number — spaces every 4 digits
  document.getElementById('cardNumber')?.addEventListener('input', e => {
    const digits = e.target.value.replace(/\D/g, '').substring(0, 16);
    e.target.value = digits.replace(/(.{4})(?=.)/g, '$1 ');
  });

  // auto-format: expiry — insert slash after 2 digits
  document.getElementById('cardExpiry')?.addEventListener('input', e => {
    let v = e.target.value.replace(/\D/g, '').substring(0, 4);
    if (v.length >= 3) v = v.substring(0, 2) + '/' + v.substring(2);
    e.target.value = v;
  });

  // auto-uppercase: cardholder name
  document.getElementById('cardholderName')?.addEventListener('input', e => {
    const pos = e.target.selectionStart;
    e.target.value = e.target.value.toUpperCase();
    e.target.setSelectionRange(pos, pos);
  });
}

/* ══════════════════════════════════════════════════════
   HTTP HELPERS
   ══════════════════════════════════════════════════════ */
async function get(path) {
  const r = await fetch(API + path);
  if (!r.ok) throw new Error(await extractError(r));
  return r.json();
}

async function authGet(path) {
  const r = await fetch(API + path, { headers: HEADERS });
  if (!r.ok) throw new Error(await extractError(r));
  return r.json();
}

async function post(path, body) {
  const r = await fetch(API + path, { method: 'POST', headers: HEADERS, body: JSON.stringify(body) });
  const json = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(json.message || json.error || `HTTP ${r.status}`);
  return json;
}

async function authPost(path, body) {
  const r = await fetch(API + path, { method: 'POST', headers: HEADERS, body: JSON.stringify(body) });
  if (!r.ok) {
    const json = await r.json().catch(() => ({}));
    throw new Error(json.message || json.error || `HTTP ${r.status}`);
  }
}

async function extractError(r) {
  try { const j = await r.json(); return j.message || j.error || `HTTP ${r.status}`; }
  catch { return `HTTP ${r.status}`; }
}

/* ══════════════════════════════════════════════════════
   UI HELPERS
   ══════════════════════════════════════════════════════ */
function showAlert(containerId, msg, type) {
  const el = document.getElementById(containerId);
  if (!el) return;
  el.innerHTML = `<div class="pg-alert pg-alert-${type}">${msg}</div>`;
  setTimeout(() => { el.innerHTML = ''; }, 5000);
}

function shortId(uuid) {
  if (!uuid) return '—';
  return `${uuid.substring(0, 8)}…`;
}

function fmtTime(iso) {
  if (!iso) return '—';
  const d = new Date(iso);
  return d.toLocaleTimeString('uk-UA', { hour: '2-digit', minute: '2-digit', second: '2-digit' });
}

function fmtFullTime(iso) {
  if (!iso) return '—';
  const d = new Date(iso);
  return d.toLocaleString('uk-UA', {
    month: '2-digit', day: '2-digit',
    hour: '2-digit', minute: '2-digit', second: '2-digit'
  });
}