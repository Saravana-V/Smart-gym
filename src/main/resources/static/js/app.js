/* Smart Gym Management - admin app (plain JavaScript, no build step). */
'use strict';

// ---------------------------------------------------------------- helpers
const $ = (sel, el = document) => el.querySelector(sel);
const view = $('#view');

const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const money = n => '\u20B9' + Number(n || 0).toLocaleString('en-IN', { maximumFractionDigits: 2 });
const fmtDate = d => d ? new Date(d + 'T00:00:00').toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' }) : '\u2014';
const fmtTime = dt => dt ? new Date(dt).toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit' }) : '\u2014';
const fmtDateTime = dt => dt ? new Date(dt).toLocaleString('en-IN', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }) : '\u2014';
const isoToday = () => new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10);
const formData = form => Object.fromEntries(new FormData(form).entries());
const orNull = v => (v === undefined || v === null || String(v).trim() === '') ? null : String(v).trim();

let csrfPromise;
async function ensureCsrf() {
  if (!csrfPromise) {
    csrfPromise = fetch('/api/auth/csrf', { credentials: 'same-origin' }).then(async res => {
      if (!res.ok) throw new Error('Unable to start secure session');
      const token = await res.json();
      return token;
    }).catch(error => { csrfPromise = undefined; throw error; });
  }
  return csrfPromise;
}

async function api(method, url, body) {
  const headers = body !== undefined ? { 'Content-Type': 'application/json' } : {};
  if (!['GET', 'HEAD', 'OPTIONS'].includes(method.toUpperCase())) {
    const csrf = await ensureCsrf();
    headers[csrf.headerName] = csrf.token;
  }
  const res = await fetch(url, {
    method,
    headers,
    body: body !== undefined ? JSON.stringify(body) : undefined,
    credentials: 'same-origin'
  });
  if (res.status === 401) {
    window.location.assign('/login.html');
    return;
  }
  if (res.status === 204) return null;
  const data = await res.json().catch(() => null);
  if (!res.ok) throw new Error((data && data.error) || ('Request failed (' + res.status + ')'));
  return data;
}

let toastTimer;
function toast(message, isError = false) {
  const t = $('#toast');
  t.textContent = message;
  t.className = 'toast' + (isError ? ' error' : '');
  t.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { t.hidden = true; }, isError ? 5000 : 3000);
}

const STATUS_BADGE = {
  ACTIVE: 'green', EXPIRED: 'red', UPCOMING: 'blue', NONE: 'grey', RENEWED: 'grey', CANCELLED: 'grey',
  PAID: 'green', PENDING: 'amber', SENT: 'green', FAILED: 'red', SKIPPED: 'grey', NOT_SENT: 'grey'
};
const badge = (text, kind) => `<span class="badge ${kind || STATUS_BADGE[text] || 'grey'}">${esc(text)}</span>`;
const stat = (label, value, sub = '', tone = '') =>
  `<div class="stat ${tone}"><div class="label">${esc(label)}</div><div class="value">${esc(value)}</div><div class="sub">${esc(sub)}</div></div>`;
const options = (items, valueFn, labelFn, selected) =>
  items.map(i => `<option value="${esc(valueFn(i))}" ${valueFn(i) === selected ? 'selected' : ''}>${esc(labelFn(i))}</option>`).join('');
const NOTIF_LABEL = { T_MINUS_2: 'Reminder', EXPIRY_DAY: 'Expiry day', EXPIRED: 'Expired', FOLLOW_UP: 'Follow-up' };

// click handling: pages put their handlers in `actions`, buttons use data-action="name"
let actions = {};
document.addEventListener('click', e => {
  const el = e.target.closest('[data-action]');
  if (!el) return;
  const fn = actions[el.dataset.action];
  if (fn) { e.preventDefault(); Promise.resolve(fn(el.dataset, el)).catch(err => toast(err.message, true)); }
});

// ---------------------------------------------------------------- modal
function closeModal() { $('#modal-root').innerHTML = ''; }

function openModal({ title, body, submitLabel = 'Save', wide = false, onSubmit }) {
  const root = $('#modal-root');
  root.innerHTML = `
    <div class="modal-backdrop" id="backdrop">
      <div class="modal ${wide ? 'wide' : ''}">
        <div class="modal-head"><h2>${esc(title)}</h2><button type="button" class="modal-close" data-close aria-label="Close">&times;</button></div>
        <form id="modal-form" novalidate>
          <div class="modal-body"><div id="modal-error"></div>${body}</div>
          <div class="modal-foot">
            <button type="button" class="btn" data-close>${onSubmit ? 'Cancel' : 'Close'}</button>
            ${onSubmit ? `<button type="submit" class="btn primary">${esc(submitLabel)}</button>` : ''}
          </div>
        </form>
      </div>
    </div>`;
  root.querySelectorAll('[data-close]').forEach(b => { b.onclick = closeModal; });
  $('#backdrop').onmousedown = e => { if (e.target.id === 'backdrop') closeModal(); };
  const form = $('#modal-form');
  form.onsubmit = async e => {
    e.preventDefault();
    if (!onSubmit) return closeModal();
    const btn = form.querySelector('button[type=submit]');
    btn.disabled = true;
    try {
      await onSubmit(form);
      closeModal();
    } catch (err) {
      $('#modal-error').innerHTML = `<div class="form-error">${esc(err.message)}</div>`;
      btn.disabled = false;
    }
  };
  return form;
}

// ---------------------------------------------------------------- router
const TITLES = {
  dashboard: 'Dashboard', members: 'Members', plans: 'Membership Plans', payments: 'Payments',
  attendance: 'Attendance', trainers: 'Trainers', workouts: 'Workout Plans', reports: 'Reports & Analytics',
  notifications: 'Notifications'
};

async function route() {
  const name = (location.hash || '#dashboard').slice(1);
  const page = PAGES[name] ? name : 'dashboard';
  document.querySelectorAll('#nav a').forEach(a => a.classList.toggle('active', a.dataset.route === page));
  $('#page-title').textContent = TITLES[page];
  $('#sidebar').classList.remove('open');
  actions = {};
  view.innerHTML = '<div class="empty">Loading\u2026</div>';
  view.style.animation = 'none';
  void view.offsetWidth;
  view.style.animation = '';
  try {
    await PAGES[page]();
  } catch (e) {
    view.innerHTML = `<div class="card"><div class="form-error">${esc(e.message)}</div>
      <p class="muted">If this keeps happening, check that the backend is running and MongoDB is connected.</p></div>`;
  }
  refreshBadges();
}

async function refreshBadges() {
  try {
    const { count } = await api('GET', '/api/notifications/unread-count');
    for (const id of ['bell-count', 'nav-unread']) {
      const el = $('#' + id);
      el.textContent = count;
      el.hidden = count === 0;
    }
  } catch (_) { /* ignore */ }
}

// ---------------------------------------------------------------- dashboard
async function pageDashboard() {
  const d = await api('GET', '/api/dashboard');
  view.innerHTML = `
    <div class="grid stats">
      ${stat('Total members', d.totalMembers, 'Registered and active')}
      ${stat('Active memberships', d.activeMemberships, '', 'good')}
      ${stat('Expired memberships', d.expiredMemberships, 'Waiting for renewal', d.expiredMemberships ? 'bad' : '')}
      ${stat('Revenue this month', money(d.monthlyRevenue))}
      ${stat('Pending payments', money(d.pendingPaymentsAmount), d.pendingPaymentsCount + ' unpaid', d.pendingPaymentsCount ? 'warn' : '')}
      ${stat('Check-ins today', d.todayCheckIns)}
    </div>
    <div class="card">
      <h2>Memberships expiring in the next ${d.expiringSoonDays} days</h2>
      ${d.expiringSoon.length === 0 ? '<div class="empty">No memberships expiring soon.</div>' : `
      <div class="table-wrap"><table>
        <thead><tr><th>Member</th><th>Phone</th><th>Plan</th><th>Expires</th><th>Days left</th><th></th></tr></thead>
        <tbody>${d.expiringSoon.map(v => `
          <tr>
            <td><strong>${esc(v.member.name)}</strong></td>
            <td>${esc(v.member.phone)}</td>
            <td>${esc(v.planName)}</td>
            <td>${fmtDate(v.expiryDate)}</td>
            <td>${v.daysLeft === 0 ? badge('Today', 'red') : badge(v.daysLeft + ' day' + (v.daysLeft === 1 ? '' : 's'), v.daysLeft <= 2 ? 'amber' : 'blue')}</td>
            <td class="actions"><button class="btn sm primary" data-action="renew" data-id="${esc(v.member.id)}">Renew</button></td>
          </tr>`).join('')}
        </tbody></table></div>`}
    </div>`;
  actions = { renew: ({ id }) => openBuyModal(id) };
}

// ---------------------------------------------------------------- members
async function pageMembers() {
  const [members, trainers] = await Promise.all([api('GET', '/api/members'), api('GET', '/api/trainers')]);
  const trainerName = id => (trainers.find(t => t.id === id) || {}).name || '\u2014';

  view.innerHTML = `
    <div class="toolbar">
      <input id="member-search" type="search" placeholder="Search name or phone\u2026">
      <select id="member-filter">
        <option value="">All memberships</option>
        <option value="ACTIVE">Active</option>
        <option value="EXPIRED">Expired</option>
        <option value="NONE">No membership</option>
      </select>
      <label class="small muted" style="margin:0;display:flex;gap:6px;align-items:center"><input id="member-inactive" type="checkbox" style="width:auto"> Show deactivated</label>
      <span class="spacer"></span>
      <button class="btn primary" data-action="add">+ Register member</button>
    </div>
    <div class="card"><div class="table-wrap"><table>
      <thead><tr><th>Name</th><th>Phone</th><th>Membership</th><th>Plan</th><th>Expires</th><th>Trainer</th><th></th></tr></thead>
      <tbody id="members-body"></tbody>
    </table></div></div>`;

  const draw = () => {
    const q = $('#member-search').value.toLowerCase().trim();
    const st = $('#member-filter').value;
    const showInactive = $('#member-inactive').checked;
    const rows = members.filter(v =>
      (showInactive || v.member.active) &&
      (!st || v.status === st) &&
      (!q || (v.member.name || '').toLowerCase().includes(q) || (v.member.phone || '').includes(q)));
    $('#members-body').innerHTML = rows.length === 0
      ? '<tr><td colspan="7" class="empty">No members found.</td></tr>'
      : rows.map(v => {
        const m = v.member;
        return `<tr>
          <td><a href="#" data-action="detail" data-id="${esc(m.id)}"><strong>${esc(m.name)}</strong></a>${m.active ? '' : ' ' + badge('Deactivated', 'grey')}</td>
          <td>${esc(m.phone)}</td>
          <td>${badge(v.status)}</td>
          <td>${esc(v.planName || '\u2014')}</td>
          <td>${fmtDate(v.expiryDate)}${v.status === 'ACTIVE' && v.daysLeft <= 7 ? ' <span class="small muted">(' + v.daysLeft + 'd)</span>' : ''}</td>
          <td>${esc(trainerName(m.trainerId))}</td>
          <td class="actions">
            ${m.active ? `<button class="btn sm primary" data-action="renew" data-id="${esc(m.id)}">${v.status === 'ACTIVE' ? 'Renew' : 'Buy plan'}</button>` : ''}
            <button class="btn sm" data-action="edit" data-id="${esc(m.id)}">Edit</button>
            <button class="btn sm" data-action="toggle" data-id="${esc(m.id)}">${m.active ? 'Deactivate' : 'Activate'}</button>
            <button class="btn sm danger" data-action="delete" data-id="${esc(m.id)}">Delete</button>
          </td></tr>`;
      }).join('');
  };
  ['input', 'change'].forEach(ev => {
    $('#member-search').addEventListener(ev, draw);
    $('#member-filter').addEventListener(ev, draw);
    $('#member-inactive').addEventListener(ev, draw);
  });
  draw();

  const byId = id => members.find(v => v.member.id === id);

  const memberForm = (m = {}) => `
    <div class="row">
      <div class="field"><label>Full name *</label><input name="name" value="${esc(m.name)}" required></div>
      <div class="field"><label>Phone (WhatsApp) *</label><input name="phone" value="${esc(m.phone)}" placeholder="10-digit mobile number" required></div>
    </div>
    <div class="row">
      <div class="field"><label>Email</label><input name="email" type="email" value="${esc(m.email)}"></div>
      <div class="field"><label>Gender</label>
        <select name="gender"><option value="">\u2014</option>${['Male', 'Female', 'Other'].map(g => `<option ${m.gender === g ? 'selected' : ''}>${g}</option>`).join('')}</select></div>
    </div>
    <div class="row">
      <div class="field"><label>Date of birth</label><input name="dateOfBirth" type="date" value="${esc(m.dateOfBirth)}"></div>
      <div class="field"><label>Emergency contact</label><input name="emergencyContact" value="${esc(m.emergencyContact)}"></div>
    </div>
    <div class="field"><label>Address</label><input name="address" value="${esc(m.address)}"></div>
    <label style="display:flex;gap:8px;align-items:center"><input type="checkbox" name="whatsappOptIn" style="width:auto" ${m.whatsappOptIn ? 'checked' : ''}> Member consents to WhatsApp reminders</label>
    <div class="field"><label>Trainer</label>
      <select name="trainerId"><option value="">No trainer</option>${options(trainers.filter(t => t.active), t => t.id, t => t.name, m.trainerId)}</select></div>
    <div class="field"><label>Notes</label><textarea name="notes">${esc(m.notes)}</textarea></div>`;

  const readMember = f => {
    const d = formData(f);
    return {
      name: orNull(d.name), phone: orNull(d.phone), email: orNull(d.email), gender: orNull(d.gender),
      dateOfBirth: orNull(d.dateOfBirth), emergencyContact: orNull(d.emergencyContact), address: orNull(d.address),
      trainerId: orNull(d.trainerId), notes: orNull(d.notes), whatsappOptIn: f.elements.whatsappOptIn.checked
    };
  };

  actions = {
    add: () => openModal({
      title: 'Register new member', submitLabel: 'Register', body: memberForm(),
      onSubmit: async f => { await api('POST', '/api/members', readMember(f)); toast('Member registered'); route(); }
    }),
    edit: ({ id }) => openModal({
      title: 'Edit member', body: memberForm(byId(id).member),
      onSubmit: async f => { await api('PUT', '/api/members/' + id, readMember(f)); toast('Member updated'); route(); }
    }),
    toggle: async ({ id }) => {
      const m = byId(id).member;
      if (m.active && !confirm('Deactivate ' + m.name + '? Their pending reminders will be cancelled.')) return;
      await api('POST', `/api/members/${id}/${m.active ? 'deactivate' : 'activate'}`);
      toast(m.active ? 'Member deactivated' : 'Member activated');
      route();
    },
    delete: async ({ id }) => {
      const m = byId(id).member;
      if (!confirm('Remove ' + m.name + ' from active management? Membership, payment and attendance history will be kept.')) return;
      await api('DELETE', '/api/members/' + id);
      toast('Member removed; history kept');
      route();
    },
    renew: ({ id }) => openBuyModal(id),
    detail: ({ id }) => openMemberDetail(id)
  };
}

async function openBuyModal(memberId) {
  const [plans, mv] = await Promise.all([api('GET', '/api/plans'), api('GET', '/api/members/' + memberId)]);
  const active = plans.filter(p => p.active);
  if (active.length === 0) { toast('Create a membership plan first', true); return; }
  const running = mv.status === 'ACTIVE' || mv.status === 'UPCOMING';
  const form = openModal({
    title: (running ? 'Renew membership - ' : 'Buy membership - ') + mv.member.name,
    submitLabel: 'Confirm',
    body: `
      ${running ? `<p class="hint" style="margin-top:0">Current membership runs until <strong>${fmtDate(mv.expiryDate)}</strong>. The new one starts the next day unless you pick a start date.</p>` : ''}
      <div class="field"><label>Plan</label>
        <select name="planId">${active.map(p => `<option value="${esc(p.id)}" data-price="${p.price}">${esc(p.name)} \u2013 ${money(p.price)} (${p.durationMonths} mo)</option>`).join('')}</select></div>
      <div class="row">
        <div class="field"><label>Start date (optional)</label><input type="date" name="startDate"></div>
        <div class="field"><label>Amount paid now</label><input type="number" name="amountPaid" min="0" step="0.01" value="${active[0].price}">
          <div class="hint">Less than the price leaves a pending balance.</div></div>
      </div>
      <div class="field"><label>Payment method</label>
        <select name="method"><option value="CASH">Cash</option><option value="UPI">UPI</option><option value="CARD">Card</option><option value="BANK_TRANSFER">Bank transfer</option></select></div>
      <p class="hint">Expiry reminders for the member and the manager are scheduled automatically. Older pending reminders are cancelled.</p>`,
    onSubmit: async f => {
      const d = formData(f);
      const ms = await api('POST', '/api/memberships', {
        memberId, planId: d.planId, startDate: orNull(d.startDate),
        amountPaid: d.amountPaid === '' ? null : Number(d.amountPaid), method: d.method
      });
      toast('Membership active until ' + fmtDate(ms.expiryDate));
      route();
    }
  });
  form.elements.planId.onchange = () => {
    form.elements.amountPaid.value = form.elements.planId.selectedOptions[0].dataset.price;
  };
}

async function openMemberDetail(id) {
  const [mv, history, pays, notifs, att] = await Promise.all([
    api('GET', '/api/members/' + id), api('GET', `/api/members/${id}/memberships`),
    api('GET', '/api/payments?memberId=' + id), api('GET', '/api/notifications?memberId=' + id),
    api('GET', '/api/attendance/member/' + id)
  ]);
  const m = mv.member;
  openModal({
    title: m.name, wide: true,
    body: `
      <dl class="kv">
        <dt>Status</dt><dd>${badge(mv.status)} ${mv.planName ? esc(mv.planName) + ' until ' + fmtDate(mv.expiryDate) : ''}</dd>
        <dt>Phone</dt><dd>${esc(m.phone)}</dd>
        <dt>Email</dt><dd>${esc(m.email || '\u2014')}</dd>
        <dt>Joined</dt><dd>${fmtDate(m.joinDate)}</dd>
        <dt>Visits</dt><dd>${att.length} total</dd>
        ${m.notes ? `<dt>Notes</dt><dd>${esc(m.notes)}</dd>` : ''}
      </dl>
      <h3 style="margin-top:16px">Membership history</h3>
      ${history.length === 0 ? '<div class="empty">No memberships yet.</div>' : `<div class="table-wrap"><table>
        <thead><tr><th>Plan</th><th>Start</th><th>Expiry</th><th>Price</th><th>Status</th></tr></thead>
        <tbody>${history.map(h => `<tr><td>${esc(h.planName)}</td><td>${fmtDate(h.startDate)}</td><td>${fmtDate(h.expiryDate)}</td><td>${money(h.price)}</td><td>${badge(h.status)}</td></tr>`).join('')}</tbody></table></div>`}
      <h3 style="margin-top:16px">Payments</h3>
      ${pays.length === 0 ? '<div class="empty">No payments yet.</div>' : `<div class="table-wrap"><table>
        <thead><tr><th>Date</th><th>Amount</th><th>Status</th><th>Receipt</th></tr></thead>
        <tbody>${pays.map(p => `<tr><td>${fmtDate(p.paidDate || p.createdDate)}</td><td>${money(p.amount)}</td><td>${badge(p.status)}</td><td>${esc(p.receiptNo || '\u2014')}</td></tr>`).join('')}</tbody></table></div>`}
      <h3 style="margin-top:16px">Notifications sent to this member</h3>
      ${notifs.length === 0 ? '<div class="empty">None yet.</div>' : notifs.slice(0, 8).map(n => `<div class="notif ${n.read ? 'read' : ''}"><div class="t">${esc(n.title)}</div><div>${esc(n.message)}</div><div class="meta">${esc(n.recipientType)} \u00B7 ${fmtDateTime(n.sentAt)}</div></div>`).join('')}`
  });
}

// ---------------------------------------------------------------- plans
async function pagePlans() {
  const plans = await api('GET', '/api/plans');
  view.innerHTML = `
    <div class="toolbar"><span class="spacer"></span><button class="btn primary" data-action="add">+ New plan</button></div>
    <div class="grid cards">${plans.map(p => `
      <div class="card" style="${p.active ? '' : 'opacity:.6'}">
        <div style="display:flex;justify-content:space-between;align-items:start">
          <h2 style="margin:0">${esc(p.name)}</h2>${p.active ? badge('Active', 'green') : badge('Off', 'grey')}
        </div>
        <div style="font-size:28px;font-weight:700;margin:8px 0">${money(p.price)}</div>
        <div class="muted">${p.durationMonths} month${p.durationMonths === 1 ? '' : 's'}${p.description ? ' \u00B7 ' + esc(p.description) : ''}</div>
        <div style="margin-top:14px;display:flex;gap:8px">
          <button class="btn sm" data-action="edit" data-id="${esc(p.id)}">Edit</button>
          <button class="btn sm" data-action="toggle" data-id="${esc(p.id)}">${p.active ? 'Turn off' : 'Turn on'}</button>
        </div>
      </div>`).join('')}</div>`;

  const planForm = (p = {}) => `
    <div class="field"><label>Plan name *</label><input name="name" value="${esc(p.name)}" required></div>
    <div class="row">
      <div class="field"><label>Duration (months) *</label><input name="durationMonths" type="number" min="1" value="${esc(p.durationMonths || 1)}"></div>
      <div class="field"><label>Price (\u20B9) *</label><input name="price" type="number" min="0" step="0.01" value="${esc(p.price ?? '')}"></div>
    </div>
    <div class="field"><label>Description</label><input name="description" value="${esc(p.description)}"></div>`;
  const readPlan = (f, active = true) => {
    const d = formData(f);
    return { name: orNull(d.name), durationMonths: Number(d.durationMonths), price: Number(d.price), description: orNull(d.description), active };
  };
  actions = {
    add: () => openModal({
      title: 'New plan', body: planForm(),
      onSubmit: async f => { await api('POST', '/api/plans', readPlan(f)); toast('Plan created'); route(); }
    }),
    edit: ({ id }) => {
      const p = plans.find(x => x.id === id);
      openModal({
        title: 'Edit plan', body: planForm(p),
        onSubmit: async f => { await api('PUT', '/api/plans/' + id, readPlan(f, p.active)); toast('Plan updated'); route(); }
      });
    },
    toggle: async ({ id }) => { await api('POST', `/api/plans/${id}/toggle`); route(); }
  };
}

// ---------------------------------------------------------------- payments
async function pagePayments() {
  const [payments, members] = await Promise.all([api('GET', '/api/payments'), api('GET', '/api/members')]);
  view.innerHTML = `
    <div class="toolbar">
      <select id="pay-filter"><option value="">All payments</option><option value="PENDING">Pending</option><option value="PAID">Paid</option></select>
      <span class="spacer"></span>
      <button class="btn primary" data-action="add">+ Record payment</button>
    </div>
    <div class="card"><div class="table-wrap"><table>
      <thead><tr><th>Date</th><th>Member</th><th>Amount</th><th>Method</th><th>Status</th><th>Receipt no.</th><th>Note</th><th></th></tr></thead>
      <tbody id="pay-body"></tbody></table></div></div>`;

  const draw = () => {
    const st = $('#pay-filter').value;
    const rows = payments.filter(p => !st || p.status === st);
    $('#pay-body').innerHTML = rows.length === 0 ? '<tr><td colspan="8" class="empty">No payments.</td></tr>' : rows.map(p => `
      <tr>
        <td>${fmtDate(p.paidDate || p.createdDate)}</td>
        <td><strong>${esc(p.memberName)}</strong></td>
        <td>${money(p.amount)}</td>
        <td>${esc(p.method || '\u2014')}</td>
        <td>${badge(p.status)}${p.status === 'PENDING' && p.dueDate ? ` <span class="small muted">due ${fmtDate(p.dueDate)}</span>` : ''}</td>
        <td>${esc(p.receiptNo || '\u2014')}</td>
        <td class="small muted">${esc(p.note || '')}</td>
        <td class="actions">${p.status === 'PENDING'
        ? `<button class="btn sm primary" data-action="pay" data-id="${esc(p.id)}">Mark paid</button>`
        : `<button class="btn sm" data-action="receipt" data-id="${esc(p.id)}">Receipt</button>`}</td>
      </tr>`).join('');
  };
  $('#pay-filter').onchange = draw;
  draw();

  const methodSelect = `<select name="method"><option value="CASH">Cash</option><option value="UPI">UPI</option><option value="CARD">Card</option><option value="BANK_TRANSFER">Bank transfer</option></select>`;
  actions = {
    add: () => openModal({
      title: 'Record payment', submitLabel: 'Save',
      body: `
        <div class="field"><label>Member *</label><select name="memberId">${options(members, v => v.member.id, v => v.member.name + ' (' + v.member.phone + ')')}</select></div>
        <div class="row">
          <div class="field"><label>Amount (\u20B9) *</label><input name="amount" type="number" min="1" step="0.01"></div>
          <div class="field"><label>Status</label><select name="status"><option value="PAID">Paid now</option><option value="PENDING">Pending (to be paid later)</option></select></div>
        </div>
        <div class="field"><label>Method</label>${methodSelect}</div>
        <div class="field"><label>Note</label><input name="note" placeholder="e.g. Locker fee, personal training"></div>
        <p class="hint">Membership fees are recorded automatically when you buy or renew a plan. Use this for other charges.</p>`,
      onSubmit: async f => {
        const d = formData(f);
        await api('POST', '/api/payments', { memberId: d.memberId, amount: Number(d.amount), status: d.status, method: d.method, note: orNull(d.note) });
        toast('Payment recorded'); route();
      }
    }),
    pay: ({ id }) => openModal({
      title: 'Mark as paid', submitLabel: 'Mark paid',
      body: `<div class="field"><label>Amount received</label><input name="amount" type="number" min="0.01" step="0.01" required></div>
        <div class="field"><label>Payment method</label>${methodSelect}</div>`,
      onSubmit: async f => { const d=formData(f); await api('POST', `/api/payments/${id}/pay`, { method:d.method, amount:Number(d.amount) }); toast('Payment received'); route(); }
    }),
    receipt: async ({ id }) => {
      const w = window.open('', '_blank', 'width=480,height=680');
      if (!w) { toast('Allow pop-ups to open the receipt', true); return; }
      try {
        const r = await api('GET', `/api/payments/${id}/receipt`);
        w.document.write(`<!DOCTYPE html><html><head><title>Receipt ${esc(r.receiptNo)}</title>
          <style>body{font-family:system-ui,sans-serif;max-width:380px;margin:30px auto;padding:0 16px;color:#111}
          h1{text-align:center;margin:0 0 4px}.c{text-align:center;color:#666;margin-bottom:20px}
          table{width:100%;border-collapse:collapse}td{padding:8px 0;border-bottom:1px dashed #ccc}td+td{text-align:right}
          .total td{font-size:20px;font-weight:700;border-bottom:0}button{margin-top:22px;width:100%;padding:10px;font-size:15px}
          @media print{button{display:none}}</style></head><body>
          <h1>${esc(r.gymName)}</h1><div class="c">Payment receipt</div>
          <table>
            <tr><td>Receipt no.</td><td>${esc(r.receiptNo)}</td></tr>
            <tr><td>Date</td><td>${fmtDate(r.paidDate)}</td></tr>
            <tr><td>Member</td><td>${esc(r.memberName)}</td></tr>
            <tr><td>Description</td><td>${esc(r.note || 'Membership fee')}</td></tr>
            <tr><td>Method</td><td>${esc(r.method)}</td></tr>
            <tr class="total"><td>Amount paid</td><td>${money(r.amount)}</td></tr>
          </table>
          <button onclick="window.print()">Print receipt</button>
          <p class="c" style="margin-top:20px">Thank you!</p></body></html>`);
        w.document.close();
      } catch (e) { w.close(); toast(e.message, true); }
    }
  };
}

// ---------------------------------------------------------------- attendance
async function pageAttendance() {
  const members = await api('GET', '/api/members');
  const eligible = members.filter(v => v.member.active && v.status === 'ACTIVE');
  view.innerHTML = `
    <div class="card">
      <h2>Check in / out</h2>
      <div class="toolbar" style="margin-bottom:0">
        <select id="att-member" style="min-width:260px">${eligible.length ? options(eligible, v => v.member.id, v => v.member.name + ' (' + v.member.phone + ')') : '<option value="">No members with an active membership</option>'}</select>
        <button class="btn primary" data-action="in">Check in</button>
        <button class="btn" data-action="out">Check out</button>
      </div>
      <p class="hint">Only members with an active membership can check in.</p>
    </div>
    <div class="toolbar">
      <label style="margin:0">Date</label><input type="date" id="att-date" value="${isoToday()}">
      <span class="muted" id="att-summary"></span>
    </div>
    <div class="card"><div class="table-wrap"><table>
      <thead><tr><th>Member</th><th>Check-in</th><th>Check-out</th><th>Time spent</th></tr></thead>
      <tbody id="att-body"></tbody></table></div></div>`;

  const load = async () => {
    const rows = await api('GET', '/api/attendance?date=' + $('#att-date').value);
    const inside = rows.filter(r => !r.checkOut).length;
    $('#att-summary').textContent = rows.length + ' visit' + (rows.length === 1 ? '' : 's') + (inside ? ' \u00B7 ' + inside + ' inside now' : '');
    $('#att-body').innerHTML = rows.length === 0 ? '<tr><td colspan="4" class="empty">No attendance for this date.</td></tr>' : rows.map(r => {
      let spent = '\u2014';
      if (r.checkOut) {
        const mins = Math.round((new Date(r.checkOut) - new Date(r.checkIn)) / 60000);
        spent = mins >= 60 ? Math.floor(mins / 60) + 'h ' + (mins % 60) + 'm' : mins + ' min';
      }
      return `<tr><td><strong>${esc(r.memberName)}</strong></td><td>${fmtTime(r.checkIn)}</td>
        <td>${r.checkOut ? fmtTime(r.checkOut) : badge('Inside', 'blue')}</td><td>${spent}</td></tr>`;
    }).join('');
  };
  $('#att-date').onchange = load;
  await load();

  const act = (path, msg) => async () => {
    const memberId = $('#att-member').value;
    if (!memberId) { toast('Choose a member', true); return; }
    await api('POST', '/api/attendance/' + path, { memberId });
    toast(msg);
    $('#att-date').value = isoToday();
    await load();
  };
  actions = { in: act('check-in', 'Checked in'), out: act('check-out', 'Checked out') };
}

// ---------------------------------------------------------------- trainers
async function pageTrainers() {
  const [trainers, members] = await Promise.all([api('GET', '/api/trainers'), api('GET', '/api/members')]);
  const countFor = id => members.filter(v => v.member.trainerId === id).length;
  view.innerHTML = `
    <div class="toolbar"><span class="spacer"></span><button class="btn primary" data-action="add">+ Add trainer</button></div>
    ${trainers.length === 0 ? '<div class="card empty">No trainers yet.</div>' : ''}
    <div class="grid cards">${trainers.map(t => `
      <div class="card" style="${t.active ? '' : 'opacity:.6'}">
        <div style="display:flex;justify-content:space-between"><h2 style="margin:0">${esc(t.name)}</h2>${t.active ? '' : badge('Inactive', 'grey')}</div>
        <div class="muted">${esc(t.specialization || 'General trainer')}</div>
        <div class="small" style="margin-top:8px">${esc(t.phone || '')}${t.phone && t.email ? ' \u00B7 ' : ''}${esc(t.email || '')}</div>
        ${t.bio ? `<p class="small">${esc(t.bio)}</p>` : ''}
        <h3 style="margin-top:10px">Schedule</h3>
        ${(t.schedule || []).length ? '<ul style="margin:0;padding-left:18px">' + t.schedule.map(s => `<li>${esc(s)}</li>`).join('') + '</ul>' : '<span class="muted small">Not set</span>'}
        <div style="margin-top:14px;display:flex;gap:8px;flex-wrap:wrap">
          <button class="btn sm primary" data-action="members" data-id="${esc(t.id)}">Members (${countFor(t.id)})</button>
          <button class="btn sm" data-action="edit" data-id="${esc(t.id)}">Edit</button>
          <button class="btn sm danger" data-action="delete" data-id="${esc(t.id)}">Delete</button>
        </div>
      </div>`).join('')}</div>`;

  const form = (t = { active: true }) => `
    <div class="row">
      <div class="field"><label>Name *</label><input name="name" value="${esc(t.name)}"></div>
      <div class="field"><label>Specialization</label><input name="specialization" value="${esc(t.specialization)}" placeholder="Strength, Yoga, Cardio\u2026"></div>
    </div>
    <div class="row">
      <div class="field"><label>Phone</label><input name="phone" value="${esc(t.phone)}"></div>
      <div class="field"><label>Email</label><input name="email" type="email" value="${esc(t.email)}"></div>
    </div>
    <div class="field"><label>Bio</label><textarea name="bio">${esc(t.bio)}</textarea></div>
    <div class="field"><label>Schedule (one shift per line)</label><textarea name="schedule" placeholder="Mon-Fri 6:00-10:00">${esc((t.schedule || []).join('\n'))}</textarea></div>
    <label style="display:flex;gap:8px;align-items:center"><input type="checkbox" name="active" style="width:auto" ${t.active ? 'checked' : ''}> Active</label>`;
  const read = f => {
    const d = formData(f);
    return {
      name: orNull(d.name), specialization: orNull(d.specialization), phone: orNull(d.phone), email: orNull(d.email), bio: orNull(d.bio),
      schedule: (d.schedule || '').split('\n').map(s => s.trim()).filter(Boolean), active: f.elements.active.checked
    };
  };

  actions = {
    add: () => openModal({
      title: 'Add trainer', body: form(),
      onSubmit: async f => { await api('POST', '/api/trainers', read(f)); toast('Trainer added'); route(); }
    }),
    edit: ({ id }) => openModal({
      title: 'Edit trainer', body: form(trainers.find(t => t.id === id)),
      onSubmit: async f => { await api('PUT', '/api/trainers/' + id, read(f)); toast('Trainer updated'); route(); }
    }),
    delete: async ({ id }) => {
      if (!confirm('Delete this trainer? Their members will be left without a trainer.')) return;
      await api('DELETE', '/api/trainers/' + id); toast('Trainer deleted'); route();
    },
    members: ({ id }) => openTrainerMembers(id)
  };

  async function openTrainerMembers(id) {
    const t = trainers.find(x => x.id === id);
    const fresh = await api('GET', '/api/members');
    const assigned = fresh.filter(v => v.member.trainerId === id);
    const free = fresh.filter(v => v.member.active && v.member.trainerId !== id);
    openModal({
      title: 'Members of ' + t.name,
      body: `
        ${assigned.length === 0 ? '<div class="empty">No members assigned.</div>' : `<table><tbody>${assigned.map(v => `
          <tr><td><strong>${esc(v.member.name)}</strong> <span class="muted small">${esc(v.member.phone)}</span></td>
          <td class="actions"><button type="button" class="btn sm" data-action="unassign" data-member="${esc(v.member.id)}">Remove</button></td></tr>`).join('')}</tbody></table>`}
        <div class="field" style="margin-top:14px"><label>Assign a member</label>
          <div style="display:flex;gap:8px"><select id="assign-select">${options(free, v => v.member.id, v => v.member.name)}</select>
          <button type="button" class="btn primary" data-action="assign">Assign</button></div></div>`
    });
    Object.assign(actions, {
      assign: async () => {
        const mid = $('#assign-select').value;
        if (!mid) return;
        await api('POST', `/api/trainers/${id}/assign/${mid}`);
        toast('Member assigned'); closeModal(); route();
      },
      unassign: async ({ member }) => {
        await api('POST', `/api/trainers/none/assign/${member}`);
        toast('Member removed'); closeModal(); route();
      }
    });
  }
}

// ---------------------------------------------------------------- workouts
const DAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];

async function pageWorkouts() {
  const [plans, members, trainers] = await Promise.all([api('GET', '/api/workouts'), api('GET', '/api/members'), api('GET', '/api/trainers')]);
  view.innerHTML = `
    <div class="toolbar"><span class="spacer"></span><button class="btn primary" data-action="add">+ New workout plan</button></div>
    ${plans.length === 0 ? '<div class="card empty">No workout plans yet.</div>' : ''}
    <div class="grid cards">${plans.map(w => `
      <div class="card">
        <h2 style="margin-bottom:2px">${esc(w.name)}</h2>
        <div class="muted">For <strong>${esc(w.memberName)}</strong>${w.goal ? ' \u00B7 ' + esc(w.goal) : ''}</div>
        <div style="margin:8px 0">${(w.scheduleDays || []).map(d => badge(d, 'blue')).join(' ')}</div>
        ${(w.exercises || []).length ? `<table><tbody>${w.exercises.map(x => `
          <tr><td>${x.day ? '<span class="muted small">' + esc(x.day) + '</span><br>' : ''}${esc(x.name)}</td><td class="small" style="text-align:right;white-space:nowrap">${x.sets} \u00D7 ${x.reps}</td></tr>`).join('')}</tbody></table>` : '<div class="muted small">No exercises added.</div>'}
        <div style="margin-top:12px;display:flex;gap:8px">
          <button class="btn sm" data-action="edit" data-id="${esc(w.id)}">Edit</button>
          <button class="btn sm danger" data-action="delete" data-id="${esc(w.id)}">Delete</button>
        </div>
      </div>`).join('')}</div>`;

  const exRow = (x = {}) => `
    <div class="exercise-row">
      <input class="ex-day" placeholder="Day" value="${esc(x.day)}">
      <input class="ex-name" placeholder="Exercise" value="${esc(x.name)}">
      <input class="ex-sets" type="number" min="1" placeholder="Sets" value="${esc(x.sets || '')}">
      <input class="ex-reps" type="number" min="1" placeholder="Reps" value="${esc(x.reps || '')}">
      <button type="button" class="btn sm danger" data-action="rmEx">&times;</button>
    </div>`;

  const form = (w = {}) => `
    <div class="row">
      <div class="field"><label>Plan name *</label><input name="name" value="${esc(w.name)}" placeholder="e.g. Fat loss - 4 weeks"></div>
      <div class="field"><label>Member *</label><select name="memberId"><option value="">Choose\u2026</option>${options(members.filter(v => v.member.active), v => v.member.id, v => v.member.name, w.memberId)}</select></div>
    </div>
    <div class="row">
      <div class="field"><label>Goal</label><input name="goal" value="${esc(w.goal)}" placeholder="Strength, weight loss\u2026"></div>
      <div class="field"><label>Trainer</label><select name="trainerId"><option value="">Member's trainer</option>${options(trainers, t => t.id, t => t.name, w.trainerId)}</select></div>
    </div>
    <div class="row">
      <div class="field"><label>Start date</label><input type="date" name="startDate" value="${esc(w.startDate)}"></div>
      <div class="field"><label>End date</label><input type="date" name="endDate" value="${esc(w.endDate)}"></div>
    </div>
    <div class="field"><label>Training days</label><div class="checks">${DAYS.map(d => `<label><input type="checkbox" name="days" value="${d}" ${(w.scheduleDays || []).includes(d) ? 'checked' : ''}> ${d}</label>`).join('')}</div></div>
    <div class="field"><label>Exercises</label><div id="ex-rows">${(w.exercises && w.exercises.length ? w.exercises : [{}]).map(exRow).join('')}</div>
      <button type="button" class="btn sm" data-action="addEx">+ Add exercise</button></div>`;

  const read = f => {
    const d = formData(f);
    const exercises = [...f.querySelectorAll('.exercise-row')].map(r => ({
      day: orNull($('.ex-day', r).value), name: orNull($('.ex-name', r).value),
      sets: Number($('.ex-sets', r).value) || 0, reps: Number($('.ex-reps', r).value) || 0
    })).filter(x => x.name);
    return {
      name: orNull(d.name), memberId: orNull(d.memberId), goal: orNull(d.goal), trainerId: orNull(d.trainerId),
      startDate: orNull(d.startDate), endDate: orNull(d.endDate),
      scheduleDays: [...f.querySelectorAll('input[name=days]:checked')].map(i => i.value), exercises
    };
  };
  const modalActions = {
    addEx: () => $('#ex-rows').insertAdjacentHTML('beforeend', exRow()),
    rmEx: (_, el) => el.closest('.exercise-row').remove()
  };

  actions = {
    add: () => {
      Object.assign(actions, modalActions);
      openModal({
        title: 'New workout plan', wide: true, body: form(),
        onSubmit: async f => { await api('POST', '/api/workouts', read(f)); toast('Workout plan created'); route(); }
      });
    },
    edit: ({ id }) => {
      Object.assign(actions, modalActions);
      openModal({
        title: 'Edit workout plan', wide: true, body: form(plans.find(w => w.id === id)),
        onSubmit: async f => { await api('PUT', '/api/workouts/' + id, read(f)); toast('Workout plan updated'); route(); }
      });
    },
    delete: async ({ id }) => {
      if (!confirm('Delete this workout plan?')) return;
      await api('DELETE', '/api/workouts/' + id); toast('Deleted'); route();
    }
  };
}

// ---------------------------------------------------------------- reports
let reportYear = new Date().getFullYear();

function barChart(values, labels, fmt = v => v, dense = false) {
  const max = Math.max(...values, 1);
  return `<div class="chart ${dense ? 'dense' : ''}">${values.map((v, i) => `
    <div class="bar-col" title="${esc(labels[i])}: ${esc(fmt(v))}">
      ${dense ? '' : `<div class="bar-val">${v ? esc(fmt(v)) : ''}</div>`}
      <div class="bar" style="height:${Math.max(1, (v / max) * 140)}px"></div>
      ${dense && i % 5 !== 0 ? '' : `<div class="bar-label">${esc(labels[i])}</div>`}
    </div>`).join('')}</div>`;
}

async function pageReports() {
  const [rev, att, growth, expired] = await Promise.all([
    api('GET', '/api/reports/revenue?year=' + reportYear), api('GET', '/api/reports/attendance'),
    api('GET', '/api/reports/membership-growth?year=' + reportYear), api('GET', '/api/reports/expired')
  ]);
  const thisYear = new Date().getFullYear();
  view.innerHTML = `
    <div class="toolbar"><label style="margin:0">Year</label>
      <select id="rep-year">${[thisYear, thisYear - 1, thisYear - 2].map(y => `<option ${y === reportYear ? 'selected' : ''}>${y}</option>`).join('')}</select>
      <a class="btn sm" href="/api/reports/export/payments.xlsx">Excel export</a>
      <a class="btn sm" href="/api/reports/export/payments.pdf" target="_blank">PDF export</a></div>
    <div class="grid two">
      <div class="card"><h2>Monthly revenue ${rev.year}</h2><div class="muted small">Total ${money(rev.total)}</div>
        ${barChart(rev.months.map(m => m.revenue), rev.months.map(m => m.month), v => money(v))}</div>
      <div class="card"><h2>Membership growth ${growth.year}</h2><div class="muted small">New members per month</div>
        ${barChart(growth.months.map(m => m.newMembers), growth.months.map(m => m.month))}
        <div class="small muted" style="margin-top:8px">Members by December: ${growth.months[11].totalMembers}</div></div>
    </div>
    <div class="card"><h2>Attendance - last 30 days</h2><div class="muted small">${att.totalVisits} visits between ${fmtDate(att.from)} and ${fmtDate(att.to)}</div>
      ${barChart(att.days.map(d => d.checkIns), att.days.map(d => fmtDate(d.date).slice(0, 6)), v => v, true)}</div>
    <div class="card"><h2>Expired memberships (${expired.length})</h2>
      ${expired.length === 0 ? '<div class="empty">No expired memberships.</div>' : `<div class="table-wrap"><table>
        <thead><tr><th>Member</th><th>Phone</th><th>Plan</th><th>Expired on</th><th>Days ago</th><th></th></tr></thead>
        <tbody>${expired.map(v => `<tr><td><strong>${esc(v.member.name)}</strong></td><td>${esc(v.member.phone)}</td><td>${esc(v.planName)}</td>
          <td>${fmtDate(v.expiryDate)}</td><td>${Math.abs(v.daysLeft)}</td>
          <td class="actions">${v.member.active ? `<button class="btn sm primary" data-action="renew" data-id="${esc(v.member.id)}">Renew</button>` : ''}</td></tr>`).join('')}</tbody></table></div>`}
    </div>`;
  $('#rep-year').onchange = e => { reportYear = Number(e.target.value); route(); };
  actions = { renew: ({ id }) => openBuyModal(id) };
}

// ---------------------------------------------------------------- notifications
let notifFilter = '';

async function pageNotifications() {
  const [settings, inbox, upcoming] = await Promise.all([
    api('GET', '/api/notification-settings'),
    api('GET', '/api/notifications' + (notifFilter ? '?recipientType=' + notifFilter : '')),
    api('GET', '/api/notifications/upcoming')
  ]);
  view.innerHTML = `
    <div class="grid two">
      <div class="card">
        <h2>How expiry notifications work</h2>
        <p style="margin-top:0">When a membership is bought or renewed, four alerts are scheduled for <strong>both the member and the manager</strong>:</p>
        <table><tbody>
          <tr><td>${badge('Reminder', 'amber')}</td><td>${settings.reminderDaysBefore} days before expiry</td></tr>
          <tr><td>${badge('Expiry day', 'amber')}</td><td>On the expiry date</td></tr>
          <tr><td>${badge('Expired', 'red')}</td><td>Day after expiry &ndash; membership is marked <em>Expired</em> automatically</td></tr>
          <tr><td>${badge('Follow-up', 'blue')}</td><td>${settings.followUpDaysAfter} days after expiry, if still not renewed</td></tr>
        </tbody></table>
        <p class="hint">Renewing cancels all pending reminders. The check runs every morning at 8:00 and whenever the app starts.</p>
        <button class="btn" data-action="run">Run notification check now</button>
        <button class="btn" data-action="whatsappTest" style="margin-left:8px">Send authorized WhatsApp test</button>
      </div>
      <div class="card">
        <h2>Settings</h2>
        <form id="settings-form" novalidate>
          <div class="field"><label>Gym name</label><input name="gymName" value="${esc(settings.gymName)}"></div>
          <div class="field"><label>Gym address</label><input name="gymAddress" value="${esc(settings.gymAddress)}"></div>
          <div class="field"><label>Gym phone</label><input name="gymPhone" value="${esc(settings.gymPhone)}"></div>
          <div class="field"><label>Logo URL</label><input name="logoUrl" value="${esc(settings.logoUrl)}"></div>
          <div class="field"><label>Manager WhatsApp number</label><input name="managerPhone" value="${esc(settings.managerPhone)}" placeholder="10-digit mobile number"></div>
          <div class="row">
            <div class="field"><label>Reminder (days before expiry)</label><input name="reminderDaysBefore" type="number" min="0" value="${settings.reminderDaysBefore}"></div>
            <div class="field"><label>Follow-up (days after expiry)</label><input name="followUpDaysAfter" type="number" min="2" value="${settings.followUpDaysAfter}"></div>
          </div>
          <div class="field"><label>Notification time (HH:mm)</label><input name="notificationTime" value="${esc(settings.notificationTime || '09:00')}" pattern="[0-2][0-9]:[0-5][0-9]"></div>
          <label style="display:flex;gap:8px;align-items:center"><input type="checkbox" name="whatsappEnabled" style="width:auto" ${settings.whatsappEnabled ? 'checked' : ''}> Also send via WhatsApp</label>
          <p class="hint">WhatsApp also needs the API credentials in the server configuration (see README). Changes apply to memberships created from now on.</p>
          <button class="btn primary" type="button" data-action="save">Save settings</button>
        </form>
      </div>
    </div>

    <div class="card">
      <div class="toolbar" style="margin-bottom:8px">
        <h2 style="margin:0">Inbox</h2><span class="spacer"></span>
        <select id="notif-filter">
          <option value="">Everyone</option>
          <option value="MANAGER" ${notifFilter === 'MANAGER' ? 'selected' : ''}>Manager alerts</option>
          <option value="MEMBER" ${notifFilter === 'MEMBER' ? 'selected' : ''}>Member messages</option>
        </select>
        <button class="btn sm" data-action="readAll">Mark all read</button>
      </div>
      ${inbox.length === 0 ? '<div class="empty">No notifications yet.</div>' : inbox.map(n => `
        <div class="notif ${n.read ? 'read' : ''}">
          <div style="display:flex;justify-content:space-between;gap:10px">
            <div class="t">${esc(n.title)}</div>
            ${n.read ? '' : `<button class="btn sm" data-action="read" data-id="${esc(n.id)}">Mark read</button>`}
          </div>
          <div>${esc(n.message)}</div>
          <div class="meta">${badge(n.recipientType === 'MANAGER' ? 'Manager' : 'Member', n.recipientType === 'MANAGER' ? 'blue' : 'grey')}
            ${badge(NOTIF_LABEL[n.type] || n.type, 'amber')} \u00B7 ${fmtDateTime(n.sentAt)}
            \u00B7 WhatsApp: ${badge(n.whatsappStatus)}</div>
        </div>`).join('')}
    </div>

    <div class="card">
      <h2>Scheduled (${upcoming.length})</h2>
      ${upcoming.length === 0 ? '<div class="empty">Nothing scheduled.</div>' : `<div class="table-wrap"><table>
        <thead><tr><th>Goes out</th><th>Member</th><th>To</th><th>Stage</th></tr></thead>
        <tbody>${upcoming.slice(0, 80).map(n => `<tr><td>${fmtDate(n.scheduledDate)}</td><td>${esc(n.memberName)}</td>
          <td>${n.recipientType === 'MANAGER' ? 'Manager' : 'Member'}</td><td>${esc(NOTIF_LABEL[n.type] || n.type)}</td></tr>`).join('')}</tbody></table></div>`}
    </div>`;

  $('#notif-filter').onchange = e => { notifFilter = e.target.value; route(); };
  actions = {
    run: async () => {
      const r = await api('POST', '/api/notifications/run');
      toast(`Done: ${r.sent} sent, ${r.cancelled} cancelled, ${r.membershipsMarkedExpired} marked expired`);
      route();
    },
    whatsappTest: async () => {
      if (!confirm('Send a live WhatsApp test to the configured test recipient?')) return;
      const r = await api('POST', '/api/whatsapp/test');
      toast(r.sent ? 'Live WhatsApp test sent' : 'WhatsApp test was not sent', !r.sent);
    },
    save: async () => {
      const f = $('#settings-form');
      const d = formData(f);
      await api('PUT', '/api/notification-settings', {
        gymName: orNull(d.gymName), managerPhone: orNull(d.managerPhone),
        reminderDaysBefore: Number(d.reminderDaysBefore), followUpDaysAfter: Number(d.followUpDaysAfter),
        whatsappEnabled: f.elements.whatsappEnabled.checked, notificationTime: orNull(d.notificationTime),
        gymAddress: orNull(d.gymAddress), gymPhone: orNull(d.gymPhone), logoUrl: orNull(d.logoUrl)
      });
      toast('Settings saved');
      loadGymName();
      route();
    },
    read: async ({ id }) => { await api('POST', `/api/notifications/${id}/read`); route(); },
    readAll: async () => { await api('POST', '/api/notifications/read-all'); route(); }
  };
}

// ---------------------------------------------------------------- start
const PAGES = {
  dashboard: pageDashboard, members: pageMembers, plans: pagePlans, payments: pagePayments,
  attendance: pageAttendance, trainers: pageTrainers, workouts: pageWorkouts, reports: pageReports,
  notifications: pageNotifications
};

async function loadGymName() {
  try { $('#gym-name').textContent = (await api('GET', '/api/notification-settings')).gymName; } catch (_) { /* ignore */ }
}

$('#today').textContent = new Date().toLocaleDateString('en-IN', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });
$('#menu-btn').onclick = () => $('#sidebar').classList.toggle('open');
$('#logout-btn').onclick = async () => {
  try { await api('POST', '/api/auth/logout'); }
  finally { window.location.assign('/login.html'); }
};
window.addEventListener('hashchange', route);
ensureCsrf()
  .then(() => api('GET', '/api/auth/me'))
  .then(() => { loadGymName(); route(); })
  .catch(() => window.location.assign('/login.html'));
