/* 校园社团管理服务端内置 WebUI（v1.6）。
 * 单页应用，不依赖外部 CDN；直接由 Spring Boot 静态资源提供。
 * 定位：超级管理员 / 子管理员的后台工作台，功能与客户端管理员端对齐。
 * 注意：本工作台只保留管理员账号登录，学生核验登录由手机客户端完成。 */
(function () {
  'use strict';

  var TOKEN_KEY = 'club_webui_token';
  var USER_KEY = 'club_webui_user';

  var state = {
    token: localStorage.getItem(TOKEN_KEY) || '',
    user: readJson(localStorage.getItem(USER_KEY), null),
    access: null,
    categories: null,
    teams: null
  };

  var NAV = [
    { id: 'dashboard', label: '概览', icon: 'O', group: '工作台' },
    { id: 'teams', label: '社团管理', icon: 'T', group: '工作台' },
    { id: 'news', label: '新闻活动', icon: 'N', group: '工作台' },
    { id: 'attendance', label: '考勤管理', icon: 'A', group: '工作台' },
    { id: 'notifications', label: '我的通知', icon: 'M', group: '工作台' },
    { id: 'roster', label: '学生花名册', icon: 'R', group: '管理', admin: true },
    { id: 'applications', label: '申请审批', icon: 'P', group: '管理', admin: true },
    { id: 'reports', label: '考勤报表', icon: 'B', group: '管理', admin: true },
    { id: 'teachers', label: '教师管理', icon: 'E', group: '管理', admin: true },
    { id: 'config', label: '系统配置', icon: 'C', group: '管理', admin: true },
    { id: 'audit', label: '操作日志', icon: 'L', group: '管理', admin: true },
    { id: 'admins', label: '管理员账号', icon: 'S', group: '管理', superOnly: true },
    { id: 'data', label: '数据管理', icon: 'D', group: '系统', admin: true },
    { id: 'access', label: '连接设置', icon: 'I', group: '系统' }
  ];

  var ROLE_NAME = { '0': '普通成员', '1': '管理员', '2': '社长', '3': '指导教师' };

  /* ---------------- helpers ---------------- */

  function $(selector, root) { return (root || document).querySelector(selector); }
  function $$(selector, root) { return Array.prototype.slice.call((root || document).querySelectorAll(selector)); }

  function readJson(text, fallback) {
    try { return text ? JSON.parse(text) : fallback; } catch (e) { return fallback; }
  }

  function esc(value) {
    if (value === null || value === undefined) return '';
    return String(value)
      .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
  }

  function fmt(value) {
    if (!value) return '-';
    if (typeof value === 'string') return value.replace('T', ' ').slice(0, 19);
    var d = new Date(value);
    if (isNaN(d.getTime())) return String(value);
    return ymd(d, true);
  }

  function ymd(date, withTime) {
    var pad = function (n) { return n < 10 ? '0' + n : '' + n; };
    var text = date.getFullYear() + '-' + pad(date.getMonth() + 1) + '-' + pad(date.getDate());
    if (!withTime) return text;
    return text + ' ' + pad(date.getHours()) + ':' + pad(date.getMinutes()) + ':' + pad(date.getSeconds());
  }

  function num(value) { return value === null || value === undefined ? 0 : Number(value) || 0; }

  function isAdmin() { return !!state.user && Number(state.user.isAdmin) === 1; }
  function isSuper() { return !!state.user && Number(state.user.isSuper) === 1; }

  function buildUrl(path, query) {
    var url = new URL(path, window.location.origin);
    if (query) {
      Object.keys(query).forEach(function (key) {
        var value = query[key];
        if (value !== undefined && value !== null && value !== '') url.searchParams.set(key, value);
      });
    }
    return url.toString();
  }

  async function request(path, options) {
    options = options || {};
    var headers = {};
    if (state.token) headers.token = state.token;

    var body = options.body;
    if (body !== undefined && body !== null && !(body instanceof FormData)) {
      headers['Content-Type'] = 'application/json';
      body = JSON.stringify(body);
    }

    var response;
    try {
      response = await fetch(buildUrl(path, options.query), {
        method: options.method || 'GET',
        headers: headers,
        body: body
      });
    } catch (e) {
      throw new Error('无法连接服务端，请检查网络与服务器地址');
    }

    if (!response.ok) throw new Error('HTTP ' + response.status);

    var type = response.headers.get('content-type') || '';
    if (type.indexOf('application/json') < 0) return await response.text();

    var json = await response.json();
    if (json.code !== 200) {
      if (json.code === 401) logout(true);
      throw new Error(json.msg || '请求失败');
    }
    return json.data;
  }

  function toast(message, kind) {
    var root = $('#toast-root');
    if (!root) return;
    var el = document.createElement('div');
    el.className = 'toast ' + (kind || 'ok');
    el.textContent = message;
    root.appendChild(el);
    setTimeout(function () {
      el.style.opacity = '0';
      setTimeout(function () { if (el.parentNode) el.parentNode.removeChild(el); }, 200);
    }, 3200);
  }

  function closeModal() {
    var root = $('#modal-root');
    if (root) root.innerHTML = '';
  }

  function openModal(title, bodyHtml, onConfirm, confirmText) {
    var root = $('#modal-root');
    root.innerHTML =
      '<div class="modal-mask">' +
        '<div class="modal" role="dialog" aria-modal="true">' +
          '<div class="modal-head"><h3>' + esc(title) + '</h3><button class="modal-close" aria-label="关闭">&times;</button></div>' +
          '<div class="modal-body">' + bodyHtml + '</div>' +
          '<div class="modal-foot">' +
            '<button id="modal-cancel">取消</button>' +
            '<button id="modal-confirm" class="primary">' + esc(confirmText || '保存') + '</button>' +
          '</div>' +
        '</div>' +
      '</div>';

    $('.modal-close', root).onclick = closeModal;
    $('#modal-cancel', root).onclick = closeModal;
    $('.modal-mask', root).addEventListener('click', function (e) {
      if (e.target === $('.modal-mask', root)) closeModal();
    });
    $('#modal-confirm', root).onclick = async function () {
      var btn = $('#modal-confirm', root);
      btn.disabled = true;
      try {
        var keepOpen = await onConfirm(root);
        if (keepOpen !== false) closeModal();
      } catch (e) {
        toast(e.message || '操作失败', 'err');
      } finally {
        btn.disabled = false;
      }
    };
  }

  function fieldHtml(field, value) {
    var v = value === undefined || value === null ? '' : String(value);
    var required = field.required ? ' required' : '';
    var label = '<span>' + esc(field.label) + (field.required ? ' *' : '') + '</span>';
    if (field.type === 'textarea') {
      return '<label class="field">' + label + '<textarea name="' + esc(field.name) + '"' + required +
        ' placeholder="' + esc(field.placeholder || '') + '">' + esc(v) + '</textarea></label>';
    }
    if (field.type === 'select' || field.type === 'select-number') {
      var options = (field.options || []).map(function (opt) {
        var selected = String(opt.value) === v ? ' selected' : '';
        return '<option value="' + esc(opt.value) + '"' + selected + '>' + esc(opt.label) + '</option>';
      }).join('');
      return '<label class="field">' + label + '<select name="' + esc(field.name) + '"' + required + '>' + options + '</select></label>';
    }
    var inputType = field.type === 'password' ? 'password'
      : (field.type === 'number' ? 'number'
      : (field.type === 'date' ? 'date' : 'text'));
    return '<label class="field">' + label + '<input type="' + inputType + '" name="' + esc(field.name) +
      '" value="' + esc(v) + '"' + required + ' placeholder="' + esc(field.placeholder || '') + '"></label>';
  }

  function collectForm(fields, form) {
    var payload = {};
    fields.forEach(function (field) {
      var el = form.elements[field.name];
      if (!el) return;
      var value = el.value;
      if (field.type === 'number' || field.type === 'select-number') {
        payload[field.name] = value === '' ? null : Number(value);
      } else if (field.cast === 'array') {
        payload[field.name] = value.split(',').map(function (s) { return s.trim(); }).filter(Boolean);
      } else {
        payload[field.name] = value;
      }
    });
    return payload;
  }

  function openFormModal(title, fields, initial, submit) {
    var body = '<form id="modal-form">' + fields.map(function (f) {
      return fieldHtml(f, initial ? initial[f.name] : undefined);
    }).join('') + '</form>';
    openModal(title, body, async function () {
      var form = $('#modal-form');
      if (!form.reportValidity()) return false;
      var payload = collectForm(fields, form);
      await submit(payload);
      return true;
    });
  }

  function confirmAction(message, action) {
    openModal('请确认', '<p style="margin:0;color:var(--muted)">' + esc(message) + '</p>', async function () {
      await action();
      return true;
    }, '确认');
  }

  /**
   * 高危操作二次确认：必须输入指定文字（如社团名）+ 当前管理员密码。
   * 密码通过 POST /api/user/verify-password 校验，通过后才执行 action。
   */
  function confirmDanger(opts) {
    opts = opts || {};
    var needText = opts.requireText || '';
    var body =
      '<div class="danger-box">' + esc(opts.message || '此操作不可撤销，请谨慎确认。') + '</div>' +
      (needText
        ? '<label class="field"><span>请输入「' + esc(needText) + '」以确认</span>' +
          '<input id="danger-text" autocomplete="off" placeholder="' + esc(needText) + '"></label>'
        : '') +
      '<label class="field"><span>当前管理员密码</span>' +
      '<input id="danger-password" type="password" autocomplete="current-password" placeholder="请输入当前登录账号的密码"></label>' +
      '<div class="hint">密码校验通过后立即执行，执行后无法恢复。</div>';

    openModal(opts.title || '危险操作确认', body, async function (root) {
      var typed = needText ? (($('#danger-text', root).value || '').trim()) : '';
      if (needText && typed !== needText) {
        toast('请输入完整的名称以确认', 'err');
        return false;
      }
      var pwd = $('#danger-password', root).value || '';
      if (!pwd) {
        toast('请输入管理员密码', 'err');
        return false;
      }
      await request('/api/user/verify-password', { method: 'POST', body: { password: pwd } });
      await opts.action();
      return true;
    }, opts.confirmText || '确认执行');

    var textInput = $('#danger-text');
    var pwdInput = $('#danger-password');
    var confirmBtn = $('#modal-confirm');
    function sync() {
      var okText = !needText || (textInput && textInput.value.trim() === needText);
      var okPwd = !!(pwdInput && pwdInput.value);
      if (confirmBtn) confirmBtn.disabled = !(okText && okPwd);
    }
    if (textInput) textInput.addEventListener('input', sync);
    if (pwdInput) pwdInput.addEventListener('input', sync);
    sync();
    var first = textInput || pwdInput;
    if (first) setTimeout(function () { first.focus(); }, 60);
  }

  function pageTable(columns, rows, rowHtml, emptyText) {
    if (!rows || !rows.length) {
      return '<div class="empty">' + esc(emptyText || '暂无数据') + '</div>';
    }
    return '<div class="table-wrap"><table><thead><tr>' +
      columns.map(function (c) { return '<th>' + esc(c) + '</th>'; }).join('') +
      '</tr></thead><tbody>' + rows.map(rowHtml).join('') + '</tbody></table></div>';
  }

  /**
   * 分页条：data 为后端的 {records,total,current,size}
   */
  function pager(data, onPage) {
    if (!data) return '';
    var total = num(data.total);
    var size = num(data.size) || 20;
    var current = num(data.current) || 1;
    var pages = Math.max(1, Math.ceil(total / size));
    var html = '<div class="pager"><span>共 ' + total + ' 条 · 第 ' + current + '/' + pages + ' 页</span>' +
      '<span class="spacer"></span>' +
      '<button class="small" data-page="' + (current - 1) + '"' + (current <= 1 ? ' disabled' : '') + '>上一页</button>' +
      '<button class="small" data-page="' + (current + 1) + '"' + (current >= pages ? ' disabled' : '') + '>下一页</button>' +
      '</div>';
    setTimeout(function () {
      var root = $('#main');
      if (!root) return;
      $$('#main .pager [data-page]').forEach(function (btn) {
        btn.onclick = function () { onPage(num(btn.getAttribute('data-page'))); };
      });
    }, 0);
    return html;
  }

  function badgeForStatus(status) {
    var s = Number(status);
    if (s === 1) return '<span class="badge good">启用 / 已发布 / 通过</span>';
    if (s === 0) return '<span class="badge warn">停用 / 草稿 / 待处理</span>';
    if (s === 2) return '<span class="badge bad">拒绝 / 无效</span>';
    return '<span class="badge">' + esc(status === undefined || status === null ? '-' : status) + '</span>';
  }

  function chartHtml(items, labelKey, valueKey) {
    if (!items || !items.length) return '<div class="empty">暂无统计数据</div>';
    var max = 0;
    items.forEach(function (item) { max = Math.max(max, num(item[valueKey])); });
    if (max <= 0) max = 1;
    return '<div class="chart">' + items.map(function (item) {
      var width = Math.max(2, Math.round(num(item[valueKey]) * 100 / max));
      return '<div class="chart-row"><span class="name">' + esc(item[labelKey]) + '</span>' +
        '<span class="chart-bar"><i style="width:' + width + '%"></i></span>' +
        '<span class="num">' + esc(item[valueKey]) + '</span></div>';
    }).join('') + '</div>';
  }

  /* ---------------- access info ---------------- */

  function accessCard(info, detailed) {
    info = info || {};
    var rows = [];
    rows.push('<div class="access-row"><span class="k">本机 WebUI</span><span class="v">' +
      esc(info.localUrl || '-') + '</span><button class="copy-btn" data-copy="' + esc(info.localUrl || '') + '">复制</button></div>');

    var lanUrls = info.lanUrls || [];
    var endpoints = info.clientEndpoints || [];
    if (lanUrls.length) {
      lanUrls.forEach(function (url, i) {
        rows.push('<div class="access-row"><span class="k">局域网 WebUI</span><span class="v">' + esc(url) +
          '</span><button class="copy-btn" data-copy="' + esc(url) + '">复制</button></div>');
        rows.push('<div class="access-row"><span class="k">客户端填这里</span><span class="v"><strong>' +
          esc(endpoints[i] || '') + '</strong></span><button class="copy-btn" data-copy="' +
          esc(endpoints[i] || '') + '">复制</button></div>');
      });
    } else {
      rows.push('<div class="access-row"><span class="k">客户端填这里</span><span class="v">未检测到局域网 IPv4；请设置 ADVERTISE_IPS</span></div>');
    }

    if (info.publicBaseUrl) {
      rows.push('<div class="access-row"><span class="k">公网 WebUI</span><span class="v">' + esc(info.publicBaseUrl) +
        '</span><button class="copy-btn" data-copy="' + esc(info.publicBaseUrl) + '">复制</button></div>');
      rows.push('<div class="access-row"><span class="k">公网客户端</span><span class="v"><strong>' +
        esc(info.publicClientEndpoint || '') + '</strong></span><button class="copy-btn" data-copy="' +
        esc(info.publicClientEndpoint || '') + '">复制</button></div>');
    }

    if (detailed) {
      rows.push('<div class="access-row"><span class="k">监听地址</span><span class="v">' +
        esc(info.bindAddress || '0.0.0.0') + ':' + esc(info.port || '') + '</span></div>');
      rows.push('<div class="access-row"><span class="k">当前访问</span><span class="v">' +
        esc(info.currentAccessUrl || '-') + '</span></div>');
      rows.push('<div class="access-row"><span class="k">地址来源</span><span class="v">' +
        esc(info.addressSource || '-') + '</span></div>');
      rows.push('<div class="access-row"><span class="k">WebUI</span><span class="v">' +
        (info.enabled === false ? '已关闭' : '已启用') + '</span></div>');
    }

    return '<div class="card access-card"><h3>当前服务连接地址</h3>' + rows.join('') +
      (detailed ? '<div class="hint">' + esc(info.hint || '') + '</div>' : '') + '</div>';
  }

  async function loadAccessInfo() {
    try {
      state.access = await request('/api/webui/access-info');
    } catch (e) {
      state.access = { localUrl: location.origin + '/', lanUrls: [], clientEndpoints: [], hint: e.message };
    }
    renderAccessStrip();
    var full = $('#access-full');
    if (full) full.innerHTML = accessCard(state.access, true);
    var loginAccess = $('#login-access');
    if (loginAccess) loginAccess.innerHTML = accessCard(state.access, false);
  }

  function renderAccessStrip() {
    var strip = $('#conn-strip');
    if (!strip || !state.access) return;
    var text = '';
    if (state.access.recommendedClientEndpoint) {
      text = state.access.recommendedClientEndpoint;
    } else if (state.access.publicClientEndpoint) {
      text = state.access.publicClientEndpoint;
    } else {
      text = '未检测到局域网地址';
    }
    strip.innerHTML = '<span class="conn-label">客户端连接地址</span>' +
      '<span class="conn-pill">' + esc(text) + '</span>' +
      (state.access.version ? '<span class="hint inline">服务端 v' + esc(state.access.version) + '</span>' : '') +
      '<button class="small" data-copy="' + esc(text) + '">复制</button>' +
      '<a href="#/access">连接设置</a>';
  }

  /* ---------------- login / shell ---------------- */

  function renderLogin() {
    $('#app').innerHTML =
      '<div class="login-wrap"><div class="login-box">' +
        '<div class="login-brand">' +
          '<h1>校园社团管理</h1>' +
          '<p>服务端管理后台 · 面向超级管理员与子管理员</p>' +
          '<div id="login-access"><div class="loading">正在读取服务连接地址...</div></div>' +
        '</div>' +
        '<div class="login-card">' +
          '<div class="login-title">管理员登录</div>' +
          '<form id="login-form">' +
            '<label class="field"><span>用户名</span><input name="username" autocomplete="username" required></label>' +
            '<label class="field"><span>密码</span><input name="password" type="password" autocomplete="current-password" required></label>' +
            '<button class="primary" style="width:100%;margin-top:6px" type="submit">登录控制台</button>' +
          '</form>' +
          '<div class="hint">本后台仅供管理员使用；学生请使用手机客户端登录。首次登录后建议立即修改密码。</div>' +
        '</div>' +
      '</div></div>';

    var form = $('#login-form');
    form.onsubmit = async function (e) {
      e.preventDefault();
      var btn = $('button[type=submit]', form);
      btn.disabled = true;
      try {
        var data = await request('/api/user/login', {
          method: 'POST',
          body: { username: form.username.value.trim(), password: form.password.value }
        });
        if (Number(data.isAdmin) !== 1) {
          toast('该账号不是管理员，无法进入后台', 'err');
          return;
        }
        saveSession(data);
        toast('登录成功');
        renderApp();
      } catch (err) {
        toast(err.message, 'err');
      } finally {
        btn.disabled = false;
      }
    };
    loadAccessInfo();
  }

  function saveSession(data) {
    var token = data.token || '';
    var user = Object.assign({}, data);
    delete user.token;
    state.token = token;
    state.user = user;
    localStorage.setItem(TOKEN_KEY, token);
    localStorage.setItem(USER_KEY, JSON.stringify(user));
  }

  async function logout(silent) {
    if (state.token && !silent) {
      try { await request('/api/user/logout', { method: 'POST' }); } catch (e) { /* 忽略退出接口错误 */ }
    }
    state.token = '';
    state.user = null;
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
    renderApp();
  }

  function currentRoute() {
    var hash = location.hash || '#/dashboard';
    return hash.replace(/^#\/?/, '') || 'dashboard';
  }

  function canVisit(item) {
    if (item.superOnly && !isSuper()) return false;
    if (item.admin && !isAdmin()) return false;
    return true;
  }

  function navHtml(route) {
    var html = '';
    var lastGroup = '';
    NAV.filter(canVisit).forEach(function (item) {
      if (item.group !== lastGroup) {
        html += '<div class="nav-group-title">' + esc(item.group) + '</div>';
        lastGroup = item.group;
      }
      html += '<a class="nav-item' + (item.id === route ? ' active' : '') + '" href="#/' + item.id + '">' +
        '<span class="nav-icon">' + esc(item.icon) + '</span><span>' + esc(item.label) + '</span></a>';
    });
    return html;
  }

  function renderApp() {
    if (!state.token || !state.user) return renderLogin();

    var route = currentRoute();
    var allowed = NAV.filter(canVisit).some(function (n) { return n.id === route; });
    if (!allowed) route = 'dashboard';

    var name = state.user.nickname || state.user.username || '用户';
    $('#app').innerHTML =
      '<header class="topbar">' +
        '<button class="small ghost" id="menu-toggle">菜单</button>' +
        '<div class="brand"><span class="brand-mark">C</span><span>社团管理 WebUI</span></div>' +
        '<div class="conn-strip" id="conn-strip"><span class="loading">读取连接地址...</span></div>' +
        '<div class="user-area"><span class="avatar">' + esc(String(name).slice(0, 1)) + '</span>' +
        '<span class="name">' + esc(name) + (isSuper() ? '<em class="tag-super">超管</em>' : '') + '</span>' +
        '<button class="small" id="logout-btn">退出</button></div>' +
      '</header>' +
      '<div class="layout">' +
        '<aside class="sidebar" id="sidebar">' + navHtml(route) + '</aside>' +
        '<main class="main" id="main"><div class="loading">正在加载...</div></main>' +
      '</div>';

    $('#logout-btn').onclick = function () { logout(false); };
    $('#menu-toggle').onclick = function () { $('#sidebar').classList.toggle('open'); };
    loadAccessInfo();
    renderMain(route);
  }

  function renderMain(route) {
    var main = $('#main');
    if (!main) return;
    main.innerHTML = '<div class="loading">正在加载...</div>';
    var pages = {
      dashboard: pageDashboard,
      teams: pageTeams,
      news: pageNews,
      roster: pageRoster,
      attendance: pageAttendance,
      applications: pageApplications,
      reports: pageReports,
      teachers: pageTeachers,
      notifications: pageNotifications,
      config: pageConfig,
      audit: pageAudit,
      admins: pageAdmins,
      data: pageData,
      access: pageAccess
    };
    var render = pages[route] || pageDashboard;
    // 页面渲染异常不能只留下"正在加载..."，否则看起来就是"点不开"；统一转成可见错误卡
    try {
      var result = render(main);
      if (result && typeof result.catch === 'function') {
        result.catch(function (e) { showPageError(main, route, e); });
      }
    } catch (e) {
      showPageError(main, route, e);
    }
    $$('#sidebar .nav-item').forEach(function (a) { a.classList.remove('active'); });
    var active = $('#sidebar a[href="#/' + route + '"]');
    if (active) active.classList.add('active');
  }

  function showPageError(main, route, e) {
    if (!main) return;
    main.innerHTML = '<div class="card"><h3>页面加载失败</h3>' +
      '<div class="hint">页面：' + esc(route) + '</div>' +
      '<div class="hint">原因：' + esc((e && e.message) || String(e)) + '</div>' +
      '<div class="hint">可以切换左侧其他菜单，或刷新浏览器重试；若持续失败请查看服务端日志。</div></div>';
  }

  function head(title, desc, actions) {
    return '<div class="page-head"><div><h2>' + esc(title) + '</h2><p>' + esc(desc) + '</p></div>' +
      '<div class="page-actions">' + (actions || '') + '</div></div>';
  }

  async function getCategories() {
    if (!state.categories) state.categories = await request('/api/category/getSelectList');
    return state.categories || [];
  }

  async function getTeams() {
    if (!state.teams) {
      var data = await request('/api/team/list', { query: { currentPage: 1, pageSize: 500 } });
      state.teams = data.records || [];
    }
    return state.teams;
  }

  function teamOptions(teams, withAll) {
    var options = withAll ? [{ value: '', label: '全部社团' }] : [];
    return options.concat((teams || []).map(function (t) { return { value: t.id, label: t.name }; }));
  }

  /* ---------------- dashboard ---------------- */

  async function pageDashboard(main) {
    main.innerHTML = head('概览', '数据看板与首页聚合') +
      '<div id="stats-grid" class="grid stats-grid"></div>' +
      '<div class="grid cols-2" style="margin-top:14px">' +
        '<div class="card" id="news-chart"><h3>内容分布</h3><div class="loading">加载中...</div></div>' +
        '<div class="card" id="team-chart"><h3>社团分类</h3><div class="loading">加载中...</div></div>' +
      '</div>' +
      '<div class="grid cols-2">' +
        '<div class="card" id="trend-card"><h3>近 7 天报名趋势</h3><div class="loading">加载中...</div></div>' +
        '<div class="card" id="roster-card"><h3>花名册分布</h3><div class="loading">加载中...</div></div>' +
      '</div>';

    if (isAdmin()) {
      try {
        var stats = await request('/api/stats/overview');
        var cards = [
          ['用户数', stats.userCount], ['社团数', stats.teamCount], ['分类数', stats.categoryCount],
          ['内容数', stats.newsCount], ['有效报名', stats.signupCount]
        ];
        $('#stats-grid').innerHTML = cards.map(function (c) {
          return '<div class="stat"><div class="label">' + esc(c[0]) + '</div><div class="value">' +
            esc(c[1]) + '</div></div>';
        }).join('');
        $('#news-chart').innerHTML = '<h3>内容分布</h3>' + chartHtml(stats.newsByType, 'label', 'count');
        $('#team-chart').innerHTML = '<h3>社团分类</h3>' + chartHtml(stats.teamByCategory, 'label', 'count');
        $('#trend-card').innerHTML = '<h3>近 7 天报名趋势</h3>' + chartHtml(stats.signupTrend, 'date', 'count');
      } catch (e) {
        $('#stats-grid').innerHTML = '<div class="empty">' + esc(e.message) + '</div>';
      }

      try {
        var semesters = await request('/api/roster/semesters');
        var semester = (semesters.semesters || [])[0];
        var roster = await request('/api/roster/list', {
          query: { currentPage: 1, pageSize: 1, semester: semester }
        });
        var classList = await request('/api/roster/admin-classes', { query: { semester: semester } });
        $('#roster-card').innerHTML = '<h3>花名册分布</h3>' +
          '<div class="kv"><span class="k">当前学期</span><span class="v">' + esc(semester || '-') + '</span>' +
          '<span class="k">学生总数</span><span class="v">' + esc(num(roster.total)) + ' 人</span>' +
          '<span class="k">班级数</span><span class="v">' + esc((classList || []).length) + ' 个</span></div>' +
          '<div class="hint">数据来自服务端数据库，可在「学生花名册」中增删改查。</div>';
      } catch (e) {
        $('#roster-card').innerHTML = '<h3>花名册分布</h3><div class="empty">' + esc(e.message) + '</div>';
      }
    } else {
      $('#stats-grid').innerHTML = '<div class="empty">管理员登录后显示统计看板</div>';
      $('#news-chart').innerHTML = '<h3>内容分布</h3><div class="empty">仅管理员可见</div>';
      $('#team-chart').innerHTML = '<h3>社团分类</h3><div class="empty">仅管理员可见</div>';
      $('#trend-card').innerHTML = '<h3>近 7 天报名趋势</h3><div class="empty">仅管理员可见</div>';
      $('#roster-card').innerHTML = '<h3>花名册分布</h3><div class="empty">仅管理员可见</div>';
    }
  }

  /* ---------------- 社团管理 ---------------- */

  async function pageTeams(main) {
    var selectedTeamIds = {};
    main.innerHTML = head('社团管理', '查看、新增、编辑、删除社团，维护成员与推荐位；删错了可在「已删除社团」找回',
      isAdmin()
        ? '<button id="team-batch">批量新增</button>' +
          '<button class="danger" id="team-batch-del" disabled>批量删除</button>' +
          '<button id="team-archived">已删除社团</button>' +
          '<button class="primary" id="team-add">新增社团</button>'
        : '') +
      '<div class="card"><div class="toolbar">' +
        '<label class="field"><span>名称筛选</span><input id="team-name" placeholder="社团名称 / 负责人 / 地点"></label>' +
        '<button id="team-search">查询</button><span class="spacer"></span>' +
        '<span class="hint inline">点击社团名称可查看详情与成员</span>' +
      '</div><div id="team-table"><div class="loading">加载中...</div></div></div>';

    async function load() {
      try {
        state.teams = null;
        selectedTeamIds = {};
        syncBatchDeleteBtn();
        var data = await request('/api/team/list', {
          query: { currentPage: 1, pageSize: 200, keyword: $('#team-name').value.trim() }
        });
        var rows = data.records || [];
        var columns = ['ID', '社团名称', '分类', '负责人', '地点', '创建时间', '推荐', '操作'];
        if (isAdmin()) columns.unshift('选择');
        $('#team-table').innerHTML = pageTable(
          columns, rows, function (t) {
            var acts = '<button class="small" data-act="detail" data-id="' + t.id + '">详情/成员</button>';
            if (isAdmin()) {
              acts += '<button class="small" data-act="edit" data-id="' + t.id + '">编辑</button>' +
                '<button class="small" data-act="top" data-id="' + t.id + '">' +
                (String(t.hasTop) === '1' ? '取消推荐' : '推荐') + '</button>' +
                '<button class="small danger" data-act="delete" data-id="' + t.id + '">删除</button>';
            }
            var checkCell = isAdmin()
              ? '<td><input type="checkbox" class="team-check" data-id="' + t.id + '"></td>'
              : '';
            return '<tr>' + checkCell + '<td>' + esc(t.id) + '</td><td><a href="javascript:void(0)" data-act="detail" data-id="' + t.id + '">' +
              esc(t.name) + '</a></td><td>' + esc(categoryLabel(t.categoryId)) + '</td><td>' + esc(t.leader || '-') +
              '</td><td>' + esc(t.location || '-') + '</td><td>' + esc(fmt(t.createTime)) + '</td><td>' +
              (String(t.hasTop) === '1' ? '<span class="badge good">置顶</span>' : '<span class="badge">普通</span>') +
              '</td><td class="actions">' + acts + '</td></tr>';
          }, '暂无社团');

        $$('#team-table .team-check').forEach(function (box) {
          box.onchange = function () {
            var id = box.getAttribute('data-id');
            if (box.checked) selectedTeamIds[id] = true; else delete selectedTeamIds[id];
            syncBatchDeleteBtn();
          };
        });

        $$('#team-table [data-act]').forEach(function (btn) {
          btn.onclick = function () {
            var id = btn.getAttribute('data-id');
            var act = btn.getAttribute('data-act');
            var team = rows.find(function (t) { return String(t.id) === String(id); });
            if (!team) return;
            if (act === 'detail') return showTeamDetail(team);
            if (act === 'edit') return openTeamForm(team, load);
            if (act === 'top') {
              return request('/api/team/' + id + '/top', { method: 'PUT' })
                .then(function () { toast('已更新推荐状态'); load(); })
                .catch(function (e) { toast(e.message, 'err'); });
            }
            if (act === 'delete') {
              return confirmDanger({
                title: '删除社团',
                message: '即将删除社团「' + team.name + '」。成员记录会一并清理，相关新闻会解除社团归属，' +
                  '考勤/报表等历史数据也会一并归档。删除后可在「已删除社团」中找回。',
                requireText: team.name,
                confirmText: '确认删除',
                action: async function () {
                  await request('/api/team/' + id, { method: 'DELETE' });
                  toast('已删除社团「' + team.name + '」，可在「已删除社团」中找回');
                  load();
                }
              });
            }
          };
        });
      } catch (e) {
        $('#team-table').innerHTML = '<div class="empty">' + esc(e.message) + '</div>';
      }
    }

    function syncBatchDeleteBtn() {
      var btn = $('#team-batch-del');
      if (!btn) return;
      var count = Object.keys(selectedTeamIds).length;
      btn.disabled = count === 0;
      btn.textContent = count === 0 ? '批量删除' : ('批量删除（' + count + '）');
    }

    var batchDel = $('#team-batch-del');
    if (batchDel) {
      batchDel.onclick = function () {
        var ids = Object.keys(selectedTeamIds).map(Number);
        if (!ids.length) return;
        confirmDanger({
          title: '批量删除社团',
          message: '即将删除选中的 ' + ids.length + ' 个社团，成员、考勤、报表等关联数据会一并处理。此操作不可恢复。',
          requireText: '删除' + ids.length + '个社团',
          confirmText: '确认批量删除',
          action: async function () {
            await request('/api/team/batch-delete', { method: 'POST', body: { ids: ids } });
            toast('已删除 ' + ids.length + ' 个社团');
            load();
          }
        });
      };
    }

    function categoryLabel(id) {
      var cats = state.categories || [];
      for (var i = 0; i < cats.length; i++) {
        if (String(cats[i].value) === String(id)) return cats[i].label;
      }
      return id ? '分类 ' + id : '未分类';
    }

    async function openTeamForm(team, done) {
      var cats = await getCategories();
      var fields = [
        { name: 'name', label: '社团名称', required: true },
        { name: 'categoryId', label: '分类', type: 'select-number', options: [{ value: '', label: '未分类' }].concat(cats.map(function (c) {
          return { value: c.value, label: c.label };
        })) },
        { name: 'leader', label: '负责人' },
        { name: 'location', label: '活动地点' },
        { name: 'hasTop', label: '是否推荐（首页置顶）', type: 'select', options: [{ value: '0', label: '否' }, { value: '1', label: '是' }] },
        { name: 'image', label: '封面地址' },
        { name: 'details', label: '社团介绍', type: 'textarea' }
      ];
      var initial = team ? Object.assign({}, team, { hasTop: String(team.hasTop) }) : { hasTop: '0' };
      openFormModal(team ? '编辑社团' : '新增社团', fields, initial, async function (payload) {
        if (team) {
          await request('/api/team', { method: 'PUT', body: Object.assign({ id: team.id }, payload) });
        } else {
          await request('/api/team', { method: 'POST', body: payload });
        }
        toast(team ? '已保存' : '已新增');
        done();
      });
    }

    async function showTeamDetail(team) {
      try {
        var detail = await request('/api/team/' + team.id);
        var memberHtml = '<div class="loading" id="team-members">加载成员...</div>';
        openModal('社团详情：' + team.name,
          '<div class="kv"><span class="k">ID</span><span class="v">' + esc(detail.id) + '</span>' +
          '<span class="k">分类</span><span class="v">' + esc(categoryLabel(detail.categoryId)) + '</span>' +
          '<span class="k">负责人</span><span class="v">' + esc(detail.leader || '-') + '</span>' +
          '<span class="k">地点</span><span class="v">' + esc(detail.location || '-') + '</span>' +
          '<span class="k">创建时间</span><span class="v">' + esc(fmt(detail.createTime)) + '</span>' +
          '<span class="k">介绍</span><span class="v">' + esc(detail.details || '-') + '</span></div>' +
          '<div class="member-head"><h3>成员管理</h3>' +
          (isAdmin() ? '<button class="small primary" id="member-add">添加成员</button>' : '') + '</div>' +
          memberHtml,
          function () { return true; }, '关闭');

        async function loadMembers() {
          var rows = await request('/api/team/' + team.id + '/member-rows');
          var box = $('#team-members');
          if (!box) return;
          box.outerHTML = pageTable(['姓名', '账号', '班级', '角色', '手机号', '加入时间', '操作'], rows, function (m) {
            var acts = '';
            if (isAdmin()) {
              acts = '<button class="small" data-mact="role" data-mid="' + m.memberId + '">改角色</button>' +
                '<button class="small danger" data-mact="remove" data-mid="' + m.memberId + '">移除</button>';
            }
            return '<tr><td>' + esc(m.userName || '-') + '</td><td>' + esc(m.account || '-') + '</td><td>' +
              esc(m.className || '-') + '</td><td>' + esc(ROLE_NAME[String(m.role)] || m.role) + '</td><td>' +
              esc(m.phone || '-') + '</td><td>' + esc(m.joinTime || '-') + '</td><td class="actions">' + acts + '</td></tr>';
          }, '暂无成员').replace('<div class="table-wrap">', '<div class="table-wrap" id="team-members">');

          $$('#modal-root [data-mact]').forEach(function (btn) {
            var mid = btn.getAttribute('data-mid');
            var act = btn.getAttribute('data-mact');
            btn.onclick = function () {
              if (act === 'remove') {
                return confirmAction('确认移除该成员？', async function () {
                  await request('/api/team/' + team.id + '/member/' + mid, { method: 'DELETE' });
                  toast('已移除');
                  loadMembers();
                });
              }
              openFormModal('调整成员角色', [
                { name: 'role', label: '角色', type: 'select', options: [
                  { value: '0', label: '普通成员' }, { value: '1', label: '管理员' },
                  { value: '2', label: '社长' }, { value: '3', label: '指导教师' }
                ] }
              ], { role: '0' }, async function (payload) {
                await request('/api/team/' + team.id + '/member/' + mid, { method: 'PUT', body: payload });
                toast('已保存');
                setTimeout(loadMembers, 300);
              });
            };
          });
        }

        await loadMembers();

        var addBtn = $('#member-add');
        if (addBtn) {
          addBtn.onclick = async function () {
            var classes = [];
            try {
              var clsData = await request('/api/roster/admin-classes');
              classes = clsData.classes || [];
            } catch (e) { /* 班级下拉拿不到不阻塞 */ }

            openModal('批量添加成员',
              '<div class="batch-add-panel">' +
                '<label class="field"><span>按班级筛选</span><select id="add-class">' +
                  '<option value="">全部班级</option>' +
                  classes.map(function (c) { return '<option value="' + esc(c) + '">' + esc(c) + '</option>'; }).join('') +
                '</select></label>' +
                '<label class="field"><span>按姓名 / 手机号搜索</span>' +
                  '<div class="row-inline"><input id="add-keyword" placeholder="输入学生姓名或手机号">' +
                  '<button id="add-search">搜索</button></div></label>' +
                '<div id="add-candidates" class="hint">选择班级或输入关键字后点击搜索</div>' +
                '<div class="batch-add-toolbar">' +
                  '<button class="small" id="add-select-all">全选</button>' +
                  '<button class="small" id="add-clear">清空</button>' +
                  '<span class="spacer"></span>' +
                  '<span class="hint inline" id="add-count">已选 0 人</span>' +
                '</div>' +
                '<label class="field"><span>角色</span><select id="member-role">' +
                  '<option value="0">普通成员</option>' +
                  '<option value="2">社长</option>' +
                  '<option value="3">指导教师</option></select></label>' +
              '</div>',
              async function () {
                var checked = document.querySelectorAll('#add-candidates input[type=checkbox]:checked');
                if (!checked.length) { toast('请先选择学生', 'err'); return false; }
                var ids = Array.prototype.map.call(checked, function (box) { return Number(box.value); });
                var data = await request('/api/team/' + team.id + '/members/batch-add', {
                  method: 'POST',
                  body: { rosterIds: ids, role: $('#member-role').value }
                });
                toast('已加入 ' + data.added + ' 名成员' +
                  (data.skipped ? '，跳过 ' + data.skipped + ' 名（已在社团中）' : ''));
                setTimeout(loadMembers, 300);
                return true;
              }, '批量加入');

            var candidatesBox = $('#add-candidates');

            function syncCount() {
              var checked = document.querySelectorAll('#add-candidates input[type=checkbox]:checked');
              var counter = $('#add-count');
              if (counter) counter.textContent = '已选 ' + checked.length + ' 人';
            }

            async function searchCandidates() {
              var className = $('#add-class').value;
              var keyword = $('#add-keyword').value.trim();
              if (!className && !keyword) {
                candidatesBox.innerHTML = '<div class="empty">请选择班级或输入关键字</div>';
                return;
              }
              candidatesBox.innerHTML = '<div class="loading">搜索中...</div>';
              try {
                var data = await request('/api/roster/list', {
                  query: {
                    currentPage: 1, pageSize: 100,
                    className: className || undefined,
                    keyword: keyword || undefined
                  }
                });
                var rows = data.records || [];
                if (!rows.length) {
                  candidatesBox.innerHTML = '<div class="empty">没有匹配的学生</div>';
                  syncCount();
                  return;
                }
                candidatesBox.innerHTML = '<div class="batch-add-list">' + rows.map(function (r) {
                  return '<label class="batch-add-row">' +
                    '<input type="checkbox" data-roster="' + r.id + '">' +
                    '<span class="name">' + esc(r.realName) + '</span>' +
                    '<span class="cls">' + esc(r.className || '-') + '</span>' +
                    '<span class="cls">' + esc(r.phone || '') + '</span>' +
                    '</label>';
                }).join('') + '</div>';
                $$('#add-candidates input[type=checkbox]').forEach(function (box) {
                  box.onchange = syncCount;
                });
                syncCount();
              } catch (e) {
                candidatesBox.innerHTML = '<div class="empty">' + esc(e.message) + '</div>';
              }
            }

            $('#add-search').onclick = searchCandidates;
            $('#add-class').onchange = searchCandidates;
            $('#add-keyword').onkeydown = function (e) { if (e.key === 'Enter') searchCandidates(); };
            $('#add-select-all').onclick = function () {
              $$('#add-candidates input[type=checkbox]').forEach(function (box) { box.checked = true; });
              syncCount();
            };
            $('#add-clear').onclick = function () {
              $$('#add-candidates input[type=checkbox]').forEach(function (box) { box.checked = false; });
              syncCount();
            };
          };
        }
      } catch (e) { toast(e.message, 'err'); }
    }

    $('#team-search').onclick = load;
    $('#team-name').onkeydown = function (e) { if (e.key === 'Enter') load(); };

    var archivedBtn = $('#team-archived');
    if (archivedBtn) {
      archivedBtn.onclick = async function () {
        try {
          var rows = await request('/api/team/archived');
          openModal('已删除社团（可找回）',
            (rows && rows.length
              ? pageTable(['社团名称', '原ID', '负责人', '删除时间', '操作'], rows, function (a) {
                return '<tr><td>' + esc(a.teamName || '-') + '</td><td>' + esc(a.teamId) + '</td><td>' +
                  esc(a.leader || '-') + '</td><td>' + esc(fmt(a.deletedAt)) + '</td>' +
                  '<td class="actions"><button class="small primary" data-restore="' + a.id + '">恢复</button>' +
                  '<button class="small danger" data-purge="' + a.id + '">彻底删除</button></td></tr>';
              }, '暂无已删除社团')
              : '<div class="empty">暂无已删除的社团</div>') +
            '<div class="hint">恢复后社团成员、考勤、请假、报表等历史数据会一并还原。</div>',
            function () { return true; }, '关闭');

          $$('#modal-root [data-restore]').forEach(function (btn) {
            btn.onclick = function () {
              var id = btn.getAttribute('data-restore');
              btn.disabled = true;
              request('/api/team/archive/' + id + '/restore', { method: 'POST' })
                .then(function () {
                  toast('已恢复社团');
                  closeModal();
                  load();
                })
                .catch(function (e) { toast(e.message, 'err'); btn.disabled = false; });
            };
          });

          $$('#modal-root [data-purge]').forEach(function (btn) {
            btn.onclick = function () {
              var id = btn.getAttribute('data-purge');
              confirmDanger({
                title: '彻底删除归档',
                message: '彻底删除后该社团及其历史数据将无法再找回，请谨慎操作。',
                requireText: '彻底删除',
                confirmText: '确认彻底删除',
                action: async function () {
                  await request('/api/team/archive/' + id, { method: 'DELETE' });
                  toast('已彻底删除');
                  closeModal();
                }
              });
            };
          });
        } catch (e) { toast(e.message, 'err'); }
      };
    }

    if (isAdmin()) {
      $('#team-add').onclick = function () { openTeamForm(null, load); };
      $('#team-batch').onclick = function () {
        openModal('批量新增社团',
          '<label class="field"><span>社团名称（每行一个）</span><textarea id="batch-names" placeholder="篮球社&#10;摄影社"></textarea></label>',
          async function () {
            var names = $('#batch-names').value.split('\n').map(function (s) { return s.trim(); }).filter(Boolean);
            if (!names.length) { toast('请至少输入一个社团名称', 'err'); return false; }
            var data = await request('/api/team/batch-create', { method: 'POST', body: { names: names } });
            toast('已创建 ' + data.created + ' 个，跳过 ' + data.skipped + ' 个');
            load();
            return true;
          }, '创建');
      };
    }
    await getCategories().catch(function () {});
    load();
  }

  /* ---------------- 新闻活动 ---------------- */

  async function pageNews(main) {
    main.innerHTML = head('新闻活动', '活动、新闻与公告的统一管理',
      isAdmin() ? '<button class="primary" id="news-add">发布内容</button>' : '') +
      '<div class="card"><div class="toolbar">' +
        '<label class="field"><span>关键字</span><input id="news-title" placeholder="标题 / 正文"></label>' +
        '<label class="field"><span>类型</span><select id="news-type"><option value="">全部</option><option value="0">活动</option><option value="1">新闻</option><option value="2">公告</option></select></label>' +
        '<label class="field"><span>状态</span><select id="news-status"><option value="">全部</option><option value="1">已发布</option><option value="0">草稿</option></select></label>' +
        '<button id="news-search">查询</button>' +
      '</div><div id="news-table"><div class="loading">加载中...</div></div></div>';

    var typeName = { '0': '活动', '1': '新闻', '2': '公告' };

    async function load() {
      try {
        var data = await request('/api/news/list', {
          query: {
            currentPage: 1, pageSize: 100,
            keyword: $('#news-title').value.trim(),
            type: $('#news-type').value,
            status: $('#news-status').value
          }
        });
        var rows = data.records || [];
        $('#news-table').innerHTML = pageTable(
          ['ID', '标题', '类型', '状态', '浏览量', '创建时间', '操作'], rows, function (n) {
            var acts = '<button class="small" data-act="detail" data-id="' + n.id + '">详情</button>' +
              '<button class="small" data-act="signups" data-id="' + n.id + '">报名</button>';
            if (isAdmin()) {
              acts += '<button class="small" data-act="edit" data-id="' + n.id + '">编辑</button>' +
                '<button class="small danger" data-act="delete" data-id="' + n.id + '">删除</button>';
            }
            return '<tr><td>' + esc(n.id) + '</td><td>' + esc(n.title) + '</td><td>' +
              esc(typeName[String(n.type)] || n.type || '-') + '</td><td>' + badgeForStatus(n.status) +
              '</td><td>' + esc(n.viewCount || 0) + '</td><td>' + esc(fmt(n.createTime)) +
              '</td><td class="actions">' + acts + '</td></tr>';
          }, '暂无内容');

        $$('#news-table [data-act]').forEach(function (btn) {
          btn.onclick = function () {
            var id = btn.getAttribute('data-id');
            var row = rows.find(function (n) { return String(n.id) === String(id); });
            var act = btn.getAttribute('data-act');
            if (act === 'detail') showDetail(id);
            if (act === 'edit') openNewsForm(row, load);
            if (act === 'signups') showSignups(id);
            if (act === 'delete') confirmAction('确认删除「' + row.title + '」？', async function () {
              await request('/api/news/' + id, { method: 'DELETE' });
              toast('已删除');
              load();
            });
          };
        });
      } catch (e) { $('#news-table').innerHTML = '<div class="empty">' + esc(e.message) + '</div>'; }
    }

    async function showDetail(id) {
      try {
        var n = await request('/api/news/detail/' + id);
        openModal(n.title, '<div class="kv">' +
          '<span class="k">类型</span><span class="v">' + esc(typeName[String(n.type)] || n.type) + '</span>' +
          '<span class="k">社团ID</span><span class="v">' + esc(n.teamId || '平台') + '</span>' +
          '<span class="k">名额</span><span class="v">' + esc(n.maxParticipants || 0) + '</span>' +
          '<span class="k">浏览量</span><span class="v">' + esc(n.viewCount) + '</span>' +
          '<span class="k">创建时间</span><span class="v">' + esc(fmt(n.createTime)) + '</span></div>' +
          '<div class="hint" style="white-space:pre-wrap">' + esc(n.details || '无正文') + '</div>',
          function () { return true; }, '关闭');
      } catch (e) { toast(e.message, 'err'); }
    }

    async function showSignups(id) {
      try {
        var data = await request('/api/signup/list', { query: { newsId: id, currentPage: 1, pageSize: 100 } });
        var rows = data.records || [];
        openModal('活动报名（' + rows.length + '）', pageTable(['ID', '用户', '状态', '报名时间'], rows, function (r) {
          return '<tr><td>' + esc(r.id) + '</td><td>' + esc(r.userName || r.userId) + '</td><td>' + badgeForStatus(r.status) +
            '</td><td>' + esc(fmt(r.createTime)) + '</td></tr>';
        }, '暂无报名'), function () { return true; }, '关闭');
      } catch (e) { toast(e.message, 'err'); }
    }

    function openNewsForm(row, done) {
      var fields = [
        { name: 'title', label: '标题', required: true },
        { name: 'type', label: '类型', type: 'select', options: [
          { value: '0', label: '活动' }, { value: '1', label: '新闻' }, { value: '2', label: '公告' }
        ] },
        { name: 'teamId', label: '所属社团ID（留空为平台）', type: 'number' },
        { name: 'image', label: '封面地址' },
        { name: 'hasTop', label: '是否置顶', type: 'select', options: [
          { value: '0', label: '否' }, { value: '1', label: '是' }
        ] },
        { name: 'status', label: '状态', type: 'select-number', options: [
          { value: '1', label: '已发布' }, { value: '0', label: '草稿' }
        ] },
        { name: 'maxParticipants', label: '活动名额（0 不限）', type: 'number' },
        { name: 'details', label: '正文', type: 'textarea' }
      ];
      var initial = row ? Object.assign({}, row) : { type: '1', status: 1, hasTop: '0', maxParticipants: 0 };
      openFormModal(row ? '编辑内容' : '发布内容', fields, initial, async function (payload) {
        await request('/api/news', { method: row ? 'PUT' : 'POST', body: payload });
        toast(row ? '已保存' : '已发布');
        done();
      });
    }

    $('#news-search').onclick = load;
    if (isAdmin()) $('#news-add').onclick = function () { openNewsForm(null, load); };
    load();
  }

  /* ---------------- 学生花名册 ---------------- */

  async function pageRoster(main) {
    main.innerHTML = head('学生花名册', '真实数据库 · 支持新增、编辑、删除、启停、导入导出',
      '<button id="roster-export">导出 CSV</button>' +
      '<button id="roster-template">下载模板</button>' +
      '<button class="primary" id="roster-add">补录学生</button>') +
      '<div class="card"><div class="toolbar toolbar-wrap">' +
        '<label class="field"><span>学期</span><select id="roster-semester"><option value="">全部学期</option></select></label>' +
        '<label class="field"><span>班级</span><select id="roster-class"><option value="">全部班级</option></select></label>' +
        '<label class="field"><span>社团</span><select id="roster-team"><option value="">全部社团</option></select></label>' +
        '<label class="field"><span>关键字</span><input id="roster-name" placeholder="姓名 / 班级 / 手机号"></label>' +
        '<label class="field"><span>状态</span><select id="roster-status"><option value="">全部</option>' +
        '<option value="1">启用</option><option value="0">停用</option></select></label>' +
        '<button id="roster-search">查询</button>' +
        '<span class="spacer"></span>' +
        '<label class="field" style="min-width:170px"><span>Excel 导入</span><input id="roster-file" type="file" accept=".xlsx,.csv"></label>' +
        '<label class="field"><span>导入方式</span><select id="roster-mode">' +
        '<option value="append">增量追加</option><option value="replace">按学期重建</option></select></label>' +
        '<button id="roster-import">导入</button>' +
      '</div><div id="roster-summary" class="hint inline"></div>' +
      '<div id="roster-table"><div class="loading">加载中...</div></div></div>';

    var currentPage = 1;

    async function loadSemesters() {
      try {
        var data = await request('/api/roster/semesters');
        var list = data.semesters || [];
        $('#roster-semester').innerHTML = '<option value="">全部学期</option>' + list.map(function (s) {
          return '<option value="' + esc(s) + '">' + esc(s) + (s === data.current ? '（当前）' : '') + '</option>';
        }).join('');
        if (list.length) $('#roster-semester').value = list[0];
      } catch (e) { /* 忽略 */ }
    }

    async function loadClasses() {
      try {
        var semester = $('#roster-semester').value;
        var list = await request('/api/roster/admin-classes', { query: { semester: semester } });
        $('#roster-class').innerHTML = '<option value="">全部班级</option>' + (list || []).map(function (c) {
          return '<option value="' + esc(c) + '">' + esc(c) + '</option>';
        }).join('');
      } catch (e) { /* 忽略 */ }
    }

    function query() {
      return {
        currentPage: currentPage,
        pageSize: 20,
        semester: $('#roster-semester').value,
        className: $('#roster-class').value,
        keyword: $('#roster-name').value.trim(),
        status: $('#roster-status').value,
        teamId: $('#roster-team').value
      };
    }

    async function loadTeamOptions() {
      try {
        var teams = await getTeams();
        $('#roster-team').innerHTML = '<option value="">全部社团</option>' + (teams || []).map(function (t) {
          return '<option value="' + esc(t.id) + '">' + esc(t.name) + '</option>';
        }).join('');
      } catch (e) { /* 忽略 */ }
    }

    async function load() {
      try {
        var data = await request('/api/roster/list', { query: query() });
        var rows = data.records || [];
        $('#roster-summary').textContent = '共 ' + num(data.total) + ' 名学生' +
          (rows.length ? '，本页 ' + rows.length + ' 条' : '');
        $('#roster-table').innerHTML = pageTable(
          ['ID', '学期', '班级', '姓名', '性别', '手机号', '所属社团', '身份证', '状态', '操作'], rows, function (r) {
            return '<tr><td>' + esc(r.id) + '</td><td>' + esc(r.semester) + '</td><td><a href="javascript:void(0)" data-act="detail" data-id="' + r.id + '">' +
              esc(r.className) + '</a></td><td>' + esc(r.realName) + '</td><td>' + esc(r.gender || '-') +
              '</td><td>' + esc(r.phone || '-') + '</td><td>' + (r.teamNames
                ? esc(r.teamNames)
                : '<span class="hint">未加入</span>') +
              '</td><td>' + (r.hasIdCard ? '<span class="badge good">已录入</span>' : '<span class="badge warn">未录入</span>') +
              '</td><td>' + badgeForStatus(r.status) + '</td><td class="actions">' +
              '<button class="small" data-act="detail" data-id="' + r.id + '">详情</button>' +
              '<button class="small" data-act="edit" data-id="' + r.id + '">编辑</button>' +
              (Number(r.status) === 1
                ? '<button class="small" data-act="disable" data-id="' + r.id + '">停用</button>'
                : '<button class="small" data-act="enable" data-id="' + r.id + '">启用</button>') +
              '<button class="small danger" data-act="delete" data-id="' + r.id + '">删除</button>' +
              '</td></tr>';
          }, '暂无花名册数据') + pager(data, function (page) { currentPage = page; load(); });

        $$('#roster-table [data-act]').forEach(function (btn) {
          btn.onclick = async function () {
            var id = btn.getAttribute('data-id');
            var act = btn.getAttribute('data-act');
            var row = rows.find(function (r) { return String(r.id) === String(id); });
            if (act === 'detail') return showDetail(row);
            if (act === 'edit') return openRosterForm(row, load);
            if (act === 'delete') {
              return confirmAction('确认删除学生「' + row.className + ' · ' + row.realName + '」？删除后该生无法再核验登录。', async function () {
                await request('/api/roster/student/' + id, { method: 'DELETE' });
                toast('已删除');
                load();
              });
            }
            try {
              await request('/api/roster/student/' + id + '/' + act, { method: 'PUT' });
              toast('操作成功');
              load();
            } catch (e) { toast(e.message, 'err'); }
          };
        });
      } catch (e) { $('#roster-table').innerHTML = '<div class="empty">' + esc(e.message) + '</div>'; }
    }

    function memberRoleLabel(role) {
      var code = Number(role);
      if (code === 2) return '社长';
      if (code === 3) return '指导教师';
      return '成员';
    }

    async function refreshStudentTeams(rosterId) {
      var box = $('#stu-team-list');
      if (!box) return;
      try {
        var list = await request('/api/roster/' + rosterId + '/teams');
        if (!list || !list.length) {
          box.innerHTML = '<div class="empty">该生还没有加入任何社团</div>';
          return;
        }
        box.innerHTML = list.map(function (m) {
          var active = Number(m.status) === 1;
          return '<div class="access-list-item">' +
            '<span style="flex:1">' + esc(m.teamName) + ' · ' + esc(memberRoleLabel(m.role)) +
              (active ? '' : ' <span class="badge warn">已退出</span>') + '</span>' +
            '<button class="small" data-stu-act="role" data-member="' + esc(m.memberId) + '">改角色</button>' +
            (active ? '<button class="small danger" data-stu-act="remove" data-member="' + esc(m.memberId) + '">移出</button>' : '') +
            '</div>';
        }).join('');

        $$('#stu-team-list [data-stu-act]').forEach(function (btn) {
          btn.onclick = async function () {
            var memberId = btn.getAttribute('data-member');
            var act = btn.getAttribute('data-stu-act');
            if (act === 'remove') {
              try {
                await request('/api/roster/' + rosterId + '/teams/' + memberId, { method: 'DELETE' });
                toast('已移出社团');
                refreshStudentTeams(rosterId);
                load();
              } catch (e) { toast(e.message, 'err'); }
              return;
            }
            openFormModal('调整社团角色', [
              { name: 'role', label: '角色', type: 'select-number', options: [
                { value: '0', label: '普通成员' },
                { value: '2', label: '社长' },
                { value: '3', label: '指导教师' }
              ] }
            ], { role: 0 }, async function (payload) {
              await request('/api/roster/' + rosterId + '/teams/' + memberId, { method: 'PUT', body: payload });
              toast('角色已更新');
              refreshStudentTeams(rosterId);
              load();
            });
          };
        });
      } catch (e) {
        box.innerHTML = '<div class="empty">' + esc(e.message) + '</div>';
      }
    }

    async function showDetail(row) {
      try {
        var r = await request('/api/roster/' + row.id);
        openModal('学生详情：' + r.realName,
          '<div class="kv">' +
          '<span class="k">ID</span><span class="v">' + esc(r.id) + '</span>' +
          '<span class="k">学期</span><span class="v">' + esc(r.semester) + '</span>' +
          '<span class="k">班级</span><span class="v">' + esc(r.className) + '</span>' +
          '<span class="k">姓名</span><span class="v">' + esc(r.realName) + '</span>' +
          '<span class="k">性别</span><span class="v">' + esc(r.gender || '-') + '</span>' +
          '<span class="k">手机号</span><span class="v">' + esc(r.phone || '未录入') + '</span>' +
          '<span class="k">身份证</span><span class="v">' + (r.hasIdCard ? '已录入（仅存哈希）' : '未录入') + '</span>' +
          '<span class="k">状态</span><span class="v">' + (Number(r.status) === 1 ? '启用' : '停用') + '</span>' +
          '<span class="k">建档时间</span><span class="v">' + esc(fmt(r.createTime)) + '</span>' +
          '<span class="k">最后修改</span><span class="v">' + esc(fmt(r.updateTime)) + '</span>' +
          '</div>' +
          '<div class="member-head"><h3>所属社团</h3><span class="spacer"></span>' +
            '<button class="small primary" id="stu-team-add">加入社团</button></div>' +
          '<div id="stu-team-list"><div class="loading">加载社团...</div></div>',
          function () { return true; }, '关闭');

        refreshStudentTeams(r.id);
        var addBtn = $('#stu-team-add');
        if (addBtn) {
          addBtn.onclick = async function () {
            var teams = await getTeams();
            openFormModal('把学生加入社团', [
              { name: 'teamId', label: '社团', type: 'select-number', required: true, options: (teams || []).map(function (t) {
                return { value: t.id, label: t.name };
              }) },
              { name: 'role', label: '角色', type: 'select-number', options: [
                { value: '0', label: '普通成员' },
                { value: '2', label: '社长' },
                { value: '3', label: '指导教师' }
              ] }
            ], { role: 0 }, async function (payload) {
              await request('/api/roster/' + r.id + '/teams', { method: 'POST', body: payload });
              toast('已加入社团');
              refreshStudentTeams(r.id);
              load();
            });
          };
        }
      } catch (e) { toast(e.message, 'err'); }
    }

    function openRosterForm(row, done) {
      var fields = [
        { name: 'semester', label: '学期', required: true, placeholder: '如 2025-2026-1' },
        { name: 'className', label: '班级', required: true },
        { name: 'realName', label: '姓名', required: true },
        { name: 'gender', label: '性别', type: 'select', options: [
          { value: '', label: '未填' }, { value: '男', label: '男' }, { value: '女', label: '女' }
        ] },
        { name: 'phone', label: '手机号（可留空）' },
        { name: 'idCard', label: row ? '身份证号（留空表示不修改）' : '身份证号（可留空）' },
        { name: 'status', label: '状态', type: 'select-number', options: [
          { value: '1', label: '启用' }, { value: '0', label: '停用' }
        ] }
      ];
      var initial = row ? Object.assign({}, row) : {
        semester: $('#roster-semester').value || '', className: $('#roster-class').value || '', status: 1
      };
      openFormModal(row ? '编辑学生' : '补录学生', fields, initial, async function (payload) {
        if (row) {
          await request('/api/roster/student/' + row.id, { method: 'PUT', body: payload });
          toast('已保存');
        } else {
          await request('/api/roster/student', { method: 'POST', body: payload });
          toast('补录成功');
        }
        done();
      });
    }

    $('#roster-search').onclick = function () { currentPage = 1; load(); };
    $('#roster-name').onkeydown = function (e) { if (e.key === 'Enter') { currentPage = 1; load(); } };
    $('#roster-semester').onchange = function () { currentPage = 1; loadClasses(); load(); };
    $('#roster-class').onchange = function () { currentPage = 1; load(); };
    $('#roster-status').onchange = function () { currentPage = 1; load(); };
    $('#roster-team').onchange = function () { currentPage = 1; load(); };

    $('#roster-add').onclick = function () { openRosterForm(null, load); };

    $('#roster-export').onclick = function () {
      var q = query();
      var url = buildUrl('/api/roster/export', {
        semester: q.semester, className: q.className, realName: q.realName, status: q.status
      });
      fetch(url, { headers: { token: state.token } })
        .then(function (r) {
          if (!r.ok) throw new Error('导出失败（HTTP ' + r.status + '）');
          return r.blob();
        })
        .then(function (blob) {
          var a = document.createElement('a');
          a.href = URL.createObjectURL(blob);
          a.download = '花名册-' + ymd(new Date(), false) + '.csv';
          a.click();
          setTimeout(function () { URL.revokeObjectURL(a.href); }, 2000);
        })
        .catch(function (e) { toast(e.message, 'err'); });
    };

    $('#roster-template').onclick = function () {
      window.open(buildUrl('/api/roster/template', {}), '_blank');
    };

    $('#roster-import').onclick = async function () {
      var input = $('#roster-file');
      if (!input.files || !input.files.length) return toast('请先选择 Excel 文件', 'err');
      var form = new FormData();
      form.append('file', input.files[0]);
      form.append('mode', $('#roster-mode').value);
      if ($('#roster-semester').value) form.append('semester', $('#roster-semester').value);
      try {
        var data = await request('/api/roster/import', { method: 'POST', body: form });
        var errors = (data.errors || []).slice(0, 20).map(function (e) {
          return '第 ' + e.row + ' 行：' + e.msg;
        }).join('<br>');
        openModal('导入结果',
          '<div class="kv"><span class="k">总行数</span><span class="v">' + esc(data.total) + '</span>' +
          '<span class="k">成功</span><span class="v">' + esc(data.success) + '</span>' +
          '<span class="k">失败</span><span class="v">' + esc(data.failed) + '</span></div>' +
          (errors ? '<div class="hint">' + errors + '</div>' : '<div class="hint">全部导入成功</div>'),
          function () { return true; }, '关闭');
        load();
      } catch (e) { toast(e.message, 'err'); }
    };

    await loadSemesters();
    await loadClasses();
    await loadTeamOptions();
    load();
  }

  /* ---------------- 考勤管理 ---------------- */

  async function pageAttendance(main) {
    main.innerHTML = head('考勤管理', '发起考勤场次、查看签到名单',
      '<button class="primary" id="attendance-add">发起考勤</button>') +
      '<div class="card"><div class="toolbar">' +
        '<label class="field" style="min-width:240px"><span>选择社团</span><select id="attendance-team"></select></label>' +
        '<button id="attendance-search">查询场次</button>' +
      '</div><div id="attendance-table"><div class="loading">加载中...</div></div></div>';

    var teams = [];
    try {
      var data = await request('/api/team/list', { query: { currentPage: 1, pageSize: 200 } });
      teams = data.records || [];
      $('#attendance-team').innerHTML = '<option value="">请选择社团</option>' + teams.map(function (t) {
        return '<option value="' + t.id + '">' + esc(t.name) + '</option>';
      }).join('');
      if (teams.length) $('#attendance-team').value = teams[0].id;
    } catch (e) {
      $('#attendance-team').innerHTML = '<option value="">加载失败</option>';
    }

    async function load() {
      var teamId = $('#attendance-team').value;
      if (!teamId) {
        $('#attendance-table').innerHTML = '<div class="empty">请先选择社团</div>';
        return;
      }
      try {
        var sessions = await request('/api/attendance/team/' + teamId + '/sessions', {
          query: { currentPage: 1, pageSize: 100 }
        });
        var rows = sessions.records || [];
        $('#attendance-table').innerHTML = pageTable(
          ['ID', '标题', '开始时间', '结束时间', '签到人数', '状态', '操作'], rows, function (s) {
            return '<tr><td>' + esc(s.id) + '</td><td>' + esc(s.title || '-') + '</td><td>' + esc(fmt(s.startTime)) +
              '</td><td>' + esc(fmt(s.endTime)) + '</td><td>' + esc(s.signed !== undefined ? s.signed : '-') +
              '</td><td>' + (Number(s.status) === 1 ? '<span class="badge good">进行中</span>' : '<span class="badge">已结束</span>') +
              '</td><td class="actions"><button class="small" data-act="detail" data-id="' + s.id + '">名单</button>' +
              (Number(s.status) === 1 ? '<button class="small danger" data-act="close" data-id="' + s.id + '">结束</button>' : '') +
              '</td></tr>';
          }, '暂无考勤场次');

        $$('#attendance-table [data-act]').forEach(function (btn) {
          btn.onclick = async function () {
            var id = btn.getAttribute('data-id');
            if (btn.getAttribute('data-act') === 'detail') return showSession(id);
            confirmAction('确认提前结束该考勤场次？', async function () {
              await request('/api/attendance/session/' + id + '/close', { method: 'PUT' });
              toast('已结束');
              load();
            });
          };
        });
      } catch (e) { $('#attendance-table').innerHTML = '<div class="empty">' + esc(e.message) + '</div>'; }
    }

    async function showSession(id) {
      try {
        var d = await request('/api/attendance/session/' + id);
        var members = d.members || [];
        var body =
          '<div class="kv"><span class="k">签到码</span><span class="v"><strong>' + esc(d.code) + '</strong></span>' +
          '<span class="k">已签到</span><span class="v">' + esc(d.signed) + '</span>' +
          '<span class="k">开始 / 结束</span><span class="v">' + esc(fmt(d.startTime)) + ' ~ ' + esc(fmt(d.endTime)) + '</span></div>' +
          '<div class="qr-box"><div id="qr-image" class="loading">二维码生成中...</div>' +
          '<div class="hint">成员可用手机客户端扫码或输入签到码 ' + esc(d.code) + ' 签到；管理员也可在此直接点名。</div></div>' +
          pageTable(['姓名', '班级', '状态', '签到时间', '点名'], members, function (m) {
            var status = m.status === null || m.status === undefined
              ? '<span class="badge bad">未签到</span>' : badgeForStatus(m.status);
            var acts = '<button class="small" data-mark="1" data-uid="' + m.userId + '">出勤</button>' +
              '<button class="small" data-mark="2" data-uid="' + m.userId + '">迟到</button>' +
              '<button class="small" data-mark="3" data-uid="' + m.userId + '">请假</button>';
            return '<tr><td>' + esc(m.nickName || '-') + '</td><td>' + esc(m.className || '-') + '</td><td>' + status +
              '</td><td>' + esc(m.checkinTime || '-') + '</td><td class="actions">' + acts + '</td></tr>';
          }, '暂无成员');
        openModal('考勤名单：' + (d.title || id), body, function () { return true; }, '关闭');
        loadQrCode(id);

        $$('#modal-root [data-mark]').forEach(function (btn) {
          btn.onclick = async function () {
            var uid = btn.getAttribute('data-uid');
            var status = btn.getAttribute('data-mark');
            btn.disabled = true;
            try {
              await request('/api/attendance/session/' + id + '/manual', {
                method: 'POST',
                body: { userId: Number(uid), status: Number(status) }
              });
              toast('已标记');
              await showSession(id);
            } catch (e) {
              toast(e.message, 'err');
              btn.disabled = false;
            }
          };
        });
      } catch (e) { toast(e.message, 'err'); }
    }

    $('#attendance-add').onclick = function () {
      var fields = [
        { name: 'teamId', label: '社团', type: 'select-number', required: true, options: teams.map(function (t) {
          return { value: t.id, label: t.name };
        }) },
        { name: 'title', label: '场次标题' },
        { name: 'minutes', label: '有效时长（分钟）', type: 'number', required: true },
        { name: 'lateMinutes', label: '迟到阈值（分钟）', type: 'number' }
      ];
      openFormModal('发起考勤', fields, { minutes: 15, lateMinutes: 5 }, async function (payload) {
        var data = await request('/api/attendance/session', { method: 'POST', body: payload });
        toast('考勤已发起');
        load();
        // 展示签到码 + 二维码：成员可用手机客户端扫码或输入签到码
        openModal('签到码与二维码',
          '<div class="kv"><span class="k">签到码</span><span class="v"><strong>' + esc(data.code) +
          '</strong></span><span class="k">有效期至</span><span class="v">' + esc(data.expireTime) + '</span></div>' +
          '<div class="qr-box"><div id="qr-image" class="loading">二维码生成中...</div>' +
          '<div class="hint">成员用手机客户端「扫码签到」扫描此码即可签到；也可以直接输入签到码 ' + esc(data.code) + '</div></div>',
          function () { return true; }, '知道了');
        loadQrCode(data.id);
      });
    };

    $('#attendance-search').onclick = load;
    load();
  }

  /**
   * 加载考勤二维码（需带 token 头，所以走 fetch + blob 而不是 <img src>）
   */
  async function loadQrCode(sessionId) {
    var box = $('#qr-image');
    if (!box) return;
    try {
      var response = await fetch(buildUrl('/api/attendance/session/' + sessionId + '/qrcode', {}), {
        headers: { token: state.token }
      });
      if (!response.ok) throw new Error('HTTP ' + response.status);
      var blob = await response.blob();
      var url = URL.createObjectURL(blob);
      box.className = '';
      box.innerHTML = '<img alt="考勤二维码" src="' + url + '">';
    } catch (e) {
      box.className = 'empty';
      box.textContent = '二维码加载失败：' + (e.message || e);
    }
  }

  /* ---------------- 申请审批 ---------------- */

  async function pageApplications(main) {
    main.innerHTML = head('申请审批', '入社、建社、退社申请审批；建社申请通过后自动建社团',
      '<button class="primary" id="apply-new">新建建社申请</button>') +
      '<div class="card"><div class="tabs" id="apply-tabs">' +
        '<button class="active" data-kind="join">入社申请</button>' +
        '<button data-kind="team">建社申请</button>' +
        '<button data-kind="quit">退社申请</button>' +
      '</div><div id="apply-table"><div class="loading">加载中...</div></div></div>';

    var kind = 'join';
    var config = {
      join: { path: '/api/join-apply/list' },
      team: { path: '/api/team-apply/list' },
      quit: { path: '/api/quit-apply/list' }
    };

    async function load() {
      try {
        var data = await request(config[kind].path, { query: { currentPage: 1, pageSize: 100 } });
        var rows = data.records || [];
        var extraColumns = kind === 'team' ? ['申请人班级'] : [];
        var columns = ['ID', '社团/名称', '申请人'].concat(extraColumns).concat(['状态', '提交时间', '内容', '操作']);
        $('#apply-table').innerHTML = pageTable(columns, rows, function (r) {
          var summary = r.reason || r.details || r.description || r.content || r.applyReason || '-';
          var actions = '';
          if (Number(r.status) === 0) {
            actions = '<button class="small primary" data-act="approve" data-id="' + r.id + '">通过</button>' +
              '<button class="small danger" data-act="reject" data-id="' + r.id + '">拒绝</button>';
          } else {
            actions = '<span class="badge">已处理</span>';
          }
          if (kind === 'team') {
            actions += '<button class="small" data-act="edit" data-id="' + r.id + '">编辑</button>' +
              (Number(r.status) === 1 ? '' : '<button class="small danger" data-act="delete" data-id="' + r.id + '">删除</button>');
          }
          var nameCell = kind === 'team' ? esc(r.name) : esc(r.teamName || r.name || r.teamId || '-');
          var cells = '<tr><td>' + esc(r.id) + '</td><td>' + nameCell + '</td><td>' +
            esc(r.applicantName || r.userName || r.realName || r.nickName || r.userId || '-') + '</td>';
          if (kind === 'team') cells += '<td>' + esc(r.applicantClass || '-') + '</td>';
          cells += '<td>' + badgeForStatus(r.status) + '</td><td>' + esc(fmt(r.createTime)) +
            '</td><td>' + esc(String(summary).slice(0, 60)) + '</td><td class="actions">' + actions + '</td></tr>';
          return cells;
        }, '暂无申请');

        $$('#apply-table [data-act]').forEach(function (btn) {
          btn.onclick = function () {
            var id = btn.getAttribute('data-id');
            var act = btn.getAttribute('data-act');
            var row = rows.find(function (r) { return String(r.id) === String(id); });
            if (act === 'edit') return openApplyForm(row, load);
            if (act === 'delete') {
              return confirmAction('确认删除这条建社申请？', async function () {
                await request('/api/team-apply/' + id, { method: 'DELETE' });
                toast('已删除');
                load();
              });
            }
            var label = act === 'approve' ? '通过' : '拒绝';
            confirmAction('确认' + label + '该申请？' + (act === 'approve' && kind === 'team' ? '通过后会自动创建社团。' : ''), async function () {
              var path = '/api/' + kind + '-apply/' + id + '/' + act;
              await request(path, { method: 'PUT', body: act === 'reject' ? { reason: '后台审核拒绝' } : undefined });
              toast('处理成功');
              load();
            });
          };
        });
      } catch (e) { $('#apply-table').innerHTML = '<div class="empty">' + esc(e.message) + '</div>'; }
    }

    async function openApplyForm(row, done) {
      var cats = await getCategories();
      var fields = [
        { name: 'name', label: '拟成立社团名称', required: true },
        { name: 'categoryId', label: '分类', type: 'select-number', options: [{ value: '', label: '未分类' }].concat(cats.map(function (c) {
          return { value: c.value, label: c.label };
        })) },
        { name: 'applicantName', label: '申请人姓名' },
        { name: 'applicantClass', label: '申请人班级' },
        { name: 'applicantPhone', label: '申请人电话' },
        { name: 'reason', label: '申请理由', type: 'textarea' }
      ];
      var initial = row ? Object.assign({}, row) : {};
      openFormModal(row ? '编辑建社申请' : '新建建社申请', fields, initial, async function (payload) {
        if (row) {
          await request('/api/team-apply/' + row.id, { method: 'PUT', body: payload });
        } else {
          await request('/api/team-apply/admin', { method: 'POST', body: payload });
        }
        toast('已保存');
        done();
      });
    }

    $$('#apply-tabs button').forEach(function (btn) {
      btn.onclick = function () {
        kind = btn.getAttribute('data-kind');
        $$('#apply-tabs button').forEach(function (b) { b.classList.toggle('active', b === btn); });
        load();
      };
    });
    $('#apply-new').onclick = function () { openApplyForm(null, load); };
    load();
  }

  /* ---------------- 考勤报表 ---------------- */

  async function pageReports(main) {
    var teams = [];
    try { teams = await getTeams(); } catch (e) { /* 忽略 */ }

    main.innerHTML = head('考勤报表', '手动调取数据、手动生成报表；也可设置定时自动生成') +
      '<div class="card"><h3>手动生成</h3>' +
        '<div class="toolbar toolbar-wrap">' +
          '<label class="field"><span>周期类型</span><select id="report-period">' +
            '<option value="custom">自定义区间</option>' +
            '<option value="daily">昨天</option>' +
            '<option value="weekly">上周</option>' +
            '<option value="monthly">上月</option>' +
          '</select></label>' +
          '<label class="field"><span>开始日期</span><input id="report-from" type="date"></label>' +
          '<label class="field"><span>结束日期</span><input id="report-to" type="date"></label>' +
          '<label class="field"><span>社团</span><select id="report-team">' +
            teamOptions(teams, true).map(function (o) {
              return '<option value="' + esc(o.value) + '">' + esc(o.label) + '</option>';
            }).join('') + '</select></label>' +
          '<button id="report-preview">调取数据</button>' +
          '<button class="primary" id="report-generate">生成报表</button>' +
        '</div>' +
        '<div id="report-preview-box" class="hint inline">先“调取数据”核对统计，再“生成报表”写库。</div>' +
      '</div>' +
      '<div class="card"><h3>报表记录</h3><div id="report-table"><div class="loading">加载中...</div></div></div>';

    var today = new Date();
    var lastWeek = new Date(today.getTime() - 7 * 24 * 3600 * 1000);
    $('#report-from').value = ymd(lastWeek, false);
    $('#report-to').value = ymd(today, false);

    function applyPeriod(value) {
      var now = new Date();
      var from = new Date(now.getTime());
      var to = new Date(now.getTime());
      if (value === 'daily') {
        from = new Date(now.getTime() - 24 * 3600 * 1000);
        to = new Date(now.getTime() - 24 * 3600 * 1000);
      } else if (value === 'weekly') {
        var day = now.getDay() === 0 ? 7 : now.getDay();
        var lastMonday = new Date(now.getTime() - (day + 6) * 24 * 3600 * 1000);
        from = lastMonday;
        to = new Date(lastMonday.getTime() + 6 * 24 * 3600 * 1000);
      } else if (value === 'monthly') {
        var first = new Date(now.getFullYear(), now.getMonth(), 1);
        to = new Date(first.getTime() - 24 * 3600 * 1000);
        from = new Date(to.getFullYear(), to.getMonth(), 1);
      }
      if (value !== 'custom') {
        $('#report-from').value = ymd(from, false);
        $('#report-to').value = ymd(to, false);
      }
    }

    $('#report-period').onchange = function () { applyPeriod(this.value); };

    $('#report-preview').onclick = async function () {
      var box = $('#report-preview-box');
      box.innerHTML = '<div class="loading">正在调取数据...</div>';
      try {
        var data = await request('/api/report/preview', {
          query: { from: $('#report-from').value, to: $('#report-to').value, teamId: $('#report-team').value }
        });
        var rows = data.teams || [];
        var members = data.members || [];
        var memberHtml = '';
        if (members.length) {
          memberHtml = '<h3 style="margin-top:16px">成员明细（精确到人）</h3>' +
            pageTable(['社团', '班级', '姓名', '手机号', '应到', '实到', '迟到', '缺勤', '请假', '出勤率'],
              members, function (m) {
                return '<tr><td>' + esc(m.teamName || m.teamId) + '</td><td>' + esc(m.className || '-') + '</td><td>' +
                  esc(m.nickName || '-') + '</td><td>' + esc(m.phone || '-') + '</td><td>' + esc(m.shouldAttend) +
                  '</td><td>' + esc(m.attended) + '</td><td>' + esc(m.late) + '</td><td>' + esc(m.absent) +
                  '</td><td>' + esc(m.leave) + '</td><td>' + esc(m.rate) + '%</td></tr>';
              }, '暂无成员明细');
        }
        box.innerHTML = '<div class="hint">统计区间：' + esc(fmt(data.from)) + ' ~ ' + esc(fmt(data.to)) +
          '，共 ' + rows.length + ' 个社团有场次</div>' +
          pageTable(['社团', '社团ID', '场次', '成员数', '应到', '实到', '迟到', '缺勤', '请假', '出勤率'], rows, function (r) {
            return '<tr><td>' + esc(r.teamName || '-') + '</td><td>' + esc(r.teamId) + '</td><td>' + esc(r.sessions) + '</td><td>' + esc(r.members) +
              '</td><td>' + esc(r.shouldAttend) + '</td><td>' + esc(r.attended) + '</td><td>' + esc(r.late) +
              '</td><td>' + esc(r.absent) + '</td><td>' + esc(r.leave) + '</td><td>' + esc(r.rate) + '%</td></tr>';
          }, '该区间没有考勤场次，无法生成报表') + memberHtml;
      } catch (e) {
        box.innerHTML = '<div class="empty">' + esc(e.message) + '</div>';
      }
    };

    $('#report-generate').onclick = async function () {
      try {
        var data = await request('/api/report/generate', {
          method: 'POST',
          body: {
            from: $('#report-from').value,
            to: $('#report-to').value,
            teamId: $('#report-team').value || undefined,
            periodType: $('#report-period').value
          }
        });
        var skipped = (data.skipped || []).length;
        toast('已生成 ' + data.generated + ' 份报表' + (skipped ? '，' + skipped + ' 个社团无场次跳过' : ''));
        loadReports();
        $('#report-preview').click();
      } catch (e) { toast(e.message, 'err'); }
    };

    var reportPage = 1;
    async function loadReports() {
      try {
        var data = await request('/api/report/list', { query: { currentPage: reportPage, pageSize: 15 } });
        var rows = data.records || [];
        $('#report-table').innerHTML = pageTable(
          ['ID', '社团', '社团ID', '周期类型', '开始', '结束', '生成时间', '操作'], rows, function (r) {
            return '<tr><td>' + esc(r.id) + '</td><td>' + esc(r.teamName || '-') + '</td><td>' + esc(r.teamId) + '</td><td>' + esc(r.periodType) +
              '</td><td>' + esc(fmt(r.periodStart)) + '</td><td>' + esc(fmt(r.periodEnd)) + '</td><td>' +
              esc(fmt(r.createTime)) + '</td><td class="actions">' +
              '<button class="small" data-act="detail" data-id="' + r.id + '">明细</button>' +
              '<button class="small" data-act="export" data-id="' + r.id + '">导出</button>' +
              (isAdmin() ? '<button class="small danger" data-act="delete" data-id="' + r.id + '">删除</button>' : '') +
              '</td></tr>';
          }, '暂无报表，先在上方手动生成') + pager(data, function (page) { reportPage = page; loadReports(); });

        $$('#report-table [data-act]').forEach(function (btn) {
          btn.onclick = async function () {
            var id = btn.getAttribute('data-id');
            var act = btn.getAttribute('data-act');
            if (act === 'export') {
              var url = buildUrl('/api/report/' + id + '/export', {});
              fetch(url, { headers: { token: state.token } })
                .then(function (r) {
                  if (!r.ok) throw new Error('导出失败（HTTP ' + r.status + '）');
                  return r.blob();
                })
                .then(function (blob) {
                  var a = document.createElement('a');
                  a.href = URL.createObjectURL(blob);
                  a.download = '考勤报表-' + id + '.csv';
                  a.click();
                  setTimeout(function () { URL.revokeObjectURL(a.href); }, 2000);
                })
                .catch(function (e) { toast(e.message, 'err'); });
              return;
            }
            if (act === 'delete') {
              return confirmAction('确认删除该报表快照？', async function () {
                await request('/api/report/' + id, { method: 'DELETE' });
                toast('已删除');
                loadReports();
              });
            }
            try {
              var detail = await request('/api/report/detail/' + id);
              var report = detail.report || {};
              var items = detail.items || [];
              openModal('报表明细 #' + id,
                '<div class="kv"><span class="k">社团</span><span class="v">' + esc(report.teamId) + '</span>' +
                '<span class="k">周期</span><span class="v">' + esc(fmt(report.periodStart)) + ' ~ ' + esc(fmt(report.periodEnd)) + '</span>' +
                '<span class="k">快照摘要</span><span class="v">' + esc(report.summaryJson || '-') + '</span></div>' +
                pageTable(['班级', '姓名', '手机号', '应到', '实到', '缺勤', '迟到', '请假', '出勤率'], items, function (m) {
                  return '<tr><td>' + esc(m.className || '-') + '</td><td>' + esc(m.nickName || '-') + '</td><td>' +
                    esc(m.phone || '-') + '</td><td>' + esc(m.shouldAttend) + '</td><td>' + esc(m.attended) +
                    '</td><td>' + esc(m.absent) + '</td><td>' + esc(m.late) + '</td><td>' + esc(m.leave) +
                    '</td><td>' + esc(m.rate) + '%</td></tr>';
                }, '暂无明细'),
                function () { return true; }, '关闭');
            } catch (e) { toast(e.message, 'err'); }
          };
        });
      } catch (e) { $('#report-table').innerHTML = '<div class="empty">' + esc(e.message) + '</div>'; }
    }

    loadReports();
  }

  /* ---------------- 教师管理 ---------------- */

  async function pageTeachers(main) {
    main.innerHTML = head('教师管理', '教师账号（指导教师）与社团绑定',
      '<button class="primary" id="teacher-add">新增教师</button>') +
      '<div class="card"><div class="toolbar">' +
        '<label class="field"><span>关键字</span><input id="teacher-name" placeholder="姓名 / 账号 / 手机号"></label>' +
        '<button id="teacher-search">查询</button>' +
      '</div><div id="teacher-table"><div class="loading">加载中...</div></div></div>';

    var teams = [];
    try { teams = await getTeams(); } catch (e) { /* 忽略 */ }

    var page = 1;
    async function load() {
      try {
        var data = await request('/api/teacher/list', {
          query: { currentPage: page, pageSize: 20, keyword: $('#teacher-name').value.trim() }
        });
        var rows = data.records || [];
        $('#teacher-table').innerHTML = pageTable(
          ['ID', '账号', '姓名', '手机号', '状态', '操作'], rows, function (t) {
            return '<tr><td>' + esc(t.userId || t.id) + '</td><td>' + esc(t.username) + '</td><td>' +
              esc(t.nickname || '-') + '</td><td>' + esc(t.phone || '-') + '</td><td>' + badgeForStatus(t.status) +
              '</td><td class="actions">' +
              '<button class="small" data-act="edit" data-id="' + esc(t.userId || t.id) + '">编辑</button>' +
              '<button class="small" data-act="bind" data-id="' + esc(t.userId || t.id) + '">绑定社团</button>' +
              '<button class="small danger" data-act="delete" data-id="' + esc(t.userId || t.id) + '">删除</button>' +
              '</td></tr>';
          }, '暂无教师账号') + pager(data, function (p) { page = p; load(); });

        $$('#teacher-table [data-act]').forEach(function (btn) {
          var id = btn.getAttribute('data-id');
          var row = rows.find(function (t) { return String(t.userId || t.id) === String(id); });
          var act = btn.getAttribute('data-act');
          if (act === 'edit') btn.onclick = function () { openTeacherForm(row, load); };
          if (act === 'delete') btn.onclick = function () {
            confirmAction('确认删除教师「' + (row && (row.nickname || row.username)) + '」？', async function () {
              await request('/api/teacher/' + id, { method: 'DELETE' });
              toast('已删除');
              load();
            });
          };
          if (act === 'bind') btn.onclick = function () {
            openFormModal('绑定指导教师', [
              { name: 'teamId', label: '社团', type: 'select-number', required: true, options: teams.map(function (t) {
                return { value: t.id, label: t.name };
              }) }
            ], null, async function (payload) {
              await request('/api/teacher/' + id + '/bind-team', { method: 'PUT', body: payload });
              toast('已绑定');
            });
          };
        });
      } catch (e) { $('#teacher-table').innerHTML = '<div class="empty">' + esc(e.message) + '</div>'; }
    }

    function openTeacherForm(row, done) {
      var fields = [
        { name: 'username', label: '登录名（3-20 位字母数字下划线）', required: !row },
        { name: 'password', label: row ? '重置密码（留空不改）' : '初始密码（至少 8 位）', type: 'password', required: !row },
        { name: 'realName', label: '姓名', required: !row },
        { name: 'phone', label: '手机号' }
      ];
      var initial = row ? { realName: row.nickname, phone: row.phone } : {};
      openFormModal(row ? '编辑教师' : '新增教师', fields, initial, async function (payload) {
        if (row) {
          await request('/api/teacher/' + (row.userId || row.id), { method: 'PUT', body: payload });
        } else {
          await request('/api/teacher', { method: 'POST', body: payload });
        }
        toast('已保存');
        done();
      });
    }

    $('#teacher-search').onclick = function () { page = 1; load(); };
    $('#teacher-add').onclick = function () { openTeacherForm(null, load); };
    load();
  }

  /* ---------------- 我的通知 ---------------- */

  async function pageNotifications(main) {
    main.innerHTML = head('我的通知', '站内消息与已读状态',
      '<button id="notify-read-all">全部标为已读</button>') +
      '<div class="card" id="notify-list"><div class="loading">加载中...</div></div>';

    async function load() {
      try {
        var unread = await request('/api/notification/unread');
        var data = await request('/api/notification/my', { query: { currentPage: 1, pageSize: 100 } });
        var rows = data.records || [];
        $('#notify-list').innerHTML = '<h3>未读 ' + esc(unread) + ' 条</h3>' + pageTable(
          ['ID', '标题', '内容', '状态', '时间', '操作'], rows, function (n) {
            var action = Number(n.isRead || n.status || 0) === 0
              ? '<button class="small" data-id="' + n.id + '">标为已读</button>' : '<span class="badge">已读</span>';
            return '<tr><td>' + esc(n.id) + '</td><td>' + esc(n.title || '-') + '</td><td>' +
              esc(String(n.content || n.message || '-').slice(0, 80)) + '</td><td>' +
              (Number(n.isRead || n.status || 0) === 0 ? '<span class="badge info">未读</span>' : '<span class="badge good">已读</span>') +
              '</td><td>' + esc(fmt(n.createTime)) + '</td><td>' + action + '</td></tr>';
          }, '暂无通知');

        $$('#notify-list button[data-id]').forEach(function (btn) {
          btn.onclick = async function () {
            try {
              await request('/api/notification/' + btn.getAttribute('data-id') + '/read', { method: 'PUT' });
              toast('已标为已读');
              load();
            } catch (e) { toast(e.message, 'err'); }
          };
        });
      } catch (e) { $('#notify-list').innerHTML = '<div class="empty">' + esc(e.message) + '</div>'; }
    }

    $('#notify-read-all').onclick = async function () {
      try { await request('/api/notification/read-all', { method: 'PUT' }); toast('已全部标为已读'); load(); }
      catch (e) { toast(e.message, 'err'); }
    };
    load();
  }

  /* ---------------- 系统配置 ---------------- */

  async function pageConfig(main) {
    main.innerHTML = head('系统配置', '键值对配置与报表自动生成周期') +
      '<div class="card"><h3>配置项</h3><div id="config-list"><div class="loading">加载中...</div></div>' +
      '<button class="primary" id="config-save" style="margin-top:12px">保存配置</button></div>' +
      '<div class="card" id="report-card"><h3>报表周期（自动生成）</h3><div class="loading">加载中...</div></div>';

    try {
      var configs = await request('/api/config');
      $('#config-list').innerHTML = pageTable(['配置键', '配置值', '备注', '更新时间'], configs || [], function (c) {
        return '<tr><td>' + esc(c.cfgKey) + '</td><td><input data-key="' + esc(c.cfgKey) + '" value="' + esc(c.cfgValue) + '"></td>' +
          '<td>' + esc(c.remark || '-') + '</td><td>' + esc(fmt(c.updateTime)) + '</td></tr>';
      }, '暂无配置');

      $('#config-save').onclick = async function () {
        var values = {};
        $$('#config-list input[data-key]').forEach(function (input) {
          values[input.getAttribute('data-key')] = input.value;
        });
        try {
          await request('/api/config', { method: 'PUT', body: { configs: values } });
          toast('配置已保存');
        } catch (e) { toast(e.message, 'err'); }
      };
    } catch (e) { $('#config-list').innerHTML = '<div class="empty">' + esc(e.message) + '</div>'; }

    try {
      var schedule = await request('/api/config/report-schedule');
      $('#report-card').innerHTML = '<h3>报表周期（自动生成）</h3><div class="kv">' +
        '<span class="k">Cron</span><span class="v">' + esc(schedule.cron) + '</span>' +
        '<span class="k">周期类型</span><span class="v">' + esc(schedule.periodType) + '</span>' +
        '<span class="k">启用</span><span class="v">' + (schedule.enabled ? '是' : '否') + '</span></div>' +
        '<div class="hint inline">定时任务按上面的周期自动生成考勤报表；临时补报表请到「考勤报表」手动调取数据并生成。</div>' +
        '<div class="row-inline"><button id="report-edit">编辑周期</button>' +
        '<button id="report-goto">去手动生成报表</button></div>';
      $('#report-edit').onclick = function () {
        var fields = [
          { name: 'cron', label: 'Cron 表达式', required: true },
          { name: 'periodType', label: '周期类型', type: 'select', options: [
            { value: 'daily', label: '每日' }, { value: 'weekly', label: '每周' }, { value: 'monthly', label: '每月' }
          ] },
          { name: 'enabled', label: '启用', type: 'select', options: [
            { value: 'true', label: '是' }, { value: 'false', label: '否' }
          ] }
        ];
        openFormModal('编辑报表周期', fields, Object.assign({}, schedule, { enabled: String(schedule.enabled) }),
          async function (payload) {
            payload.enabled = payload.enabled === 'true';
            await request('/api/config/report-schedule', { method: 'PUT', body: payload });
            toast('已保存');
            pageConfig($('#main'));
          });
      };
      $('#report-goto').onclick = function () { location.hash = '#/reports'; };
    } catch (e) { $('#report-card').innerHTML = '<h3>报表周期</h3><div class="empty">' + esc(e.message) + '</div>'; }
  }

  /* ---------------- 操作日志 / 管理员 / 连接设置 ---------------- */

  async function pageAudit(main) {
    main.innerHTML = head('操作日志', '最近的管理员与接口操作记录') +
      '<div class="card"><div id="audit-table"><div class="loading">加载中...</div></div></div>';
    try {
      var data = await request('/api/audit/list', { query: { currentPage: 1, pageSize: 100 } });
      var rows = data.records || [];
      $('#audit-table').innerHTML = pageTable(['ID', '操作人', '方法', '路径', 'IP', '结果', '时间'], rows, function (r) {
        return '<tr><td>' + esc(r.id) + '</td><td>' + esc(r.username || r.userId || '-') + '</td><td>' + esc(r.method) +
          '</td><td>' + esc(r.path || r.uri || r.url || '-') + '</td><td>' + esc(r.ip || '-') + '</td><td>' +
          esc(r.status !== undefined ? r.status : r.result || '-') + '</td><td>' + esc(fmt(r.createTime)) + '</td></tr>';
      }, '暂无日志');
    } catch (e) { $('#audit-table').innerHTML = '<div class="empty">' + esc(e.message) + '</div>'; }
  }

  async function pageAdmins(main) {
    main.innerHTML = head('管理员账号', '仅超级管理员可用',
      '<button class="primary" id="admin-add">新增管理员</button>') +
      '<div class="card"><div id="admin-table"><div class="loading">加载中...</div></div></div>';

    var permissionItems = [];
    try {
      var perms = await request('/api/admin-account/permissions');
      permissionItems = perms || [];
    } catch (e) { /* 权限清单加载失败时矩阵会提示刷新 */ }

    function permissionChips(raw) {
      var list = Array.isArray(raw) ? raw : String(raw || '').split(',');
      var names = {};
      permissionItems.forEach(function (p) { names[p.key] = p.name || p.key; });
      var chips = list.map(function (k) { return String(k).trim(); }).filter(Boolean).map(function (k) {
        if (k === '*') return '<span class="perm-chip">全部权限</span>';
        return '<span class="perm-chip">' + esc(names[k] || k) + '</span>';
      });
      return chips.length ? '<div class="perm-chips">' + chips.join('') + '</div>' : '<span class="hint">未分配</span>';
    }

    async function load() {
      try {
        var rows = await request('/api/admin-account/list');
        $('#admin-table').innerHTML = pageTable(['ID', '用户名', '姓名', '手机号', '权限', '状态', '操作'], rows || [], function (a) {
          return '<tr><td>' + esc(a.id || a.userId) + '</td><td>' + esc(a.username) + '</td><td>' + esc(a.realName || '-') +
            '</td><td>' + esc(a.phone || '-') + '</td><td>' + permissionChips(a.permissions) + '</td><td>' + badgeForStatus(a.status) +
            '</td><td class="actions">' +
            '<button class="small" data-act="edit" data-id="' + esc(a.id || a.userId) + '">编辑</button>' +
            '<button class="small" data-act="password" data-id="' + esc(a.id || a.userId) + '">重置密码</button>' +
            '<button class="small danger" data-act="delete" data-id="' + esc(a.id || a.userId) + '">删除</button>' +
            '</td></tr>';
        }, '暂无管理员账号');

        $$('#admin-table [data-act]').forEach(function (btn) {
          var id = btn.getAttribute('data-id');
          var row = (rows || []).find(function (a) { return String(a.id || a.userId) === String(id); });
          var act = btn.getAttribute('data-act');
          if (act === 'edit') btn.onclick = function () { openAdminForm(row, load, permissionItems); };
          if (act === 'password') btn.onclick = function () {
            openFormModal('重置密码', [{ name: 'password', label: '新密码（至少 8 位）', type: 'password', required: true }], null,
              async function (payload) {
                await request('/api/admin-account/' + id + '/password', { method: 'PUT', body: payload });
                toast('密码已重置');
              });
          };
          if (act === 'delete') btn.onclick = function () {
            confirmAction('确认删除管理员「' + (row && row.username) + '」？', async function () {
              await request('/api/admin-account/' + id, { method: 'DELETE' });
              toast('已删除');
              load();
            });
          };
        });
      } catch (e) { $('#admin-table').innerHTML = '<div class="empty">' + esc(e.message) + '</div>'; }
    }

    function openAdminForm(row, done, options) {
      var groups = groupPermissions(options);
      var checked = permissionCheckedMap(row, options);
      var baseFields = [
        { name: 'username', label: '登录名', required: !row },
        { name: 'password', label: row ? '密码（留空表示不修改）' : '密码', type: 'password', required: !row },
        { name: 'realName', label: '姓名', required: true },
        { name: 'phone', label: '手机号' },
        { name: 'status', label: '状态', type: 'select-number', options: [
          { value: '1', label: '启用' }, { value: '0', label: '禁用' }
        ] }
      ];
      var initial = row ? Object.assign({}, row, {
        realName: row.realName || row.nickname || '',
        status: String(row.status === undefined || row.status === null ? 1 : row.status)
      }) : { status: '1' };

      var headHtml = baseFields.slice(0, 4).map(function (f) { return fieldHtml(f, initial[f.name]); }).join('');
      var body = '<form id="admin-form">' + headHtml +
        '<div class="field-label"><span>权限配置</span>' +
          '<button type="button" class="small" id="perm-all">全选</button>' +
          '<button type="button" class="small" id="perm-none">清空</button>' +
        '</div>' +
        permMatrixHtml(groups, checked) +
        '<div class="hint">敏感项（如花名册导入、报表导出）会要求同时拥有所属模块权限，勾选时自动带上。</div>' +
        '</form>';

      openModal(row ? '编辑管理员' : '新增管理员', body, async function (root) {
        var form = $('#admin-form', root);
        if (!form.reportValidity()) return false;
        var payload = {
          realName: (form.elements['realName'].value || '').trim(),
          phone: (form.elements['phone'].value || '').trim(),
          permissions: readPermissionSelection(root),
          status: Number(form.elements['status'].value)
        };
        if (!row) {
          payload.username = (form.elements['username'].value || '').trim();
          payload.password = form.elements['password'].value || '';
        } else if (form.elements['password'].value) {
          payload.password = form.elements['password'].value;
        }
        await request('/api/admin-account' + (row ? '/' + (row.id || row.userId) : ''), {
          method: row ? 'PUT' : 'POST', body: payload
        });
        toast('已保存');
        done();
      }, '保存');

      bindPermissionMatrix(groups);
    }

    /** 按 group 归并权限项，保持后端返回顺序 */
    function groupPermissions(options) {
      var groups = [];
      (options || []).forEach(function (item) {
        var name = item.group || '其他';
        var group = null;
        for (var i = 0; i < groups.length; i++) {
          if (groups[i].name === name) { group = groups[i]; break; }
        }
        if (!group) { group = { name: name, items: [] }; groups.push(group); }
        group.items.push(item);
      });
      return groups;
    }

    function parentKeyOf(key) {
      var idx = String(key).indexOf('.');
      return idx > 0 ? String(key).slice(0, idx) : '';
    }

    function permissionCheckedMap(row, options) {
      var map = {};
      if (!row) return map;
      var raw = row.permissions;
      var list = Array.isArray(raw) ? raw : String(raw || '').split(',');
      var valid = {};
      (options || []).forEach(function (o) { valid[o.key] = true; });
      list.forEach(function (key) {
        var k = String(key).trim();
        if (k && k !== '*' && valid[k]) map[k] = true;
      });
      return map;
    }

    function permMatrixHtml(groups, checked) {
      if (!groups.length) return '<div class="empty">权限清单加载失败，请刷新页面后重试</div>';
      return '<div class="perm-matrix">' + groups.map(function (group) {
        return '<div class="perm-group" data-perm-group="' + esc(group.name) + '">' +
          '<div class="perm-group-head"><strong>' + esc(group.name) + '</strong><span class="spacer"></span>' +
            '<button type="button" class="small" data-perm-group-all="' + esc(group.name) + '">全选</button>' +
            '<button type="button" class="small" data-perm-group-none="' + esc(group.name) + '">清空</button>' +
          '</div>' +
          group.items.map(function (item) {
            var parent = parentKeyOf(item.key);
            return '<label class="perm-item' + (parent ? ' child' : '') + '">' +
              '<input type="checkbox" data-perm-key="' + esc(item.key) + '"' +
                (parent ? ' data-perm-parent="' + esc(parent) + '"' : '') +
                (checked[item.key] ? ' checked' : '') + '>' +
              '<span><span class="perm-name">' + esc(item.name || item.key) + '</span>' +
                (item.sensitive ? '<span class="perm-tag">敏感</span>' : '') +
                '<br><span class="perm-key">' + esc(item.key) + '</span></span></label>';
          }).join('') +
        '</div>';
      }).join('') + '</div>';
    }

    function bindPermissionMatrix(groups) {
      var boxes = $$('#modal-root [data-perm-key]');
      function boxOf(key) {
        for (var i = 0; i < boxes.length; i++) {
          if (boxes[i].getAttribute('data-perm-key') === key) return boxes[i];
        }
        return null;
      }
      function childrenOf(key) {
        return boxes.filter(function (b) { return b.getAttribute('data-perm-parent') === key; });
      }
      boxes.forEach(function (box) {
        box.onchange = function () {
          var key = box.getAttribute('data-perm-key');
          var parent = box.getAttribute('data-perm-parent');
          if (box.checked && parent) {
            var parentBox = boxOf(parent);
            if (parentBox) parentBox.checked = true;
          }
          if (!box.checked) {
            childrenOf(key).forEach(function (child) { child.checked = false; });
          }
        };
      });
      function setGroup(groupName, value) {
        boxes.forEach(function (box) {
          if (box.closest('[data-perm-group]').getAttribute('data-perm-group') === groupName) {
            box.checked = value;
          }
        });
      }
      $$('#modal-root [data-perm-group-all]').forEach(function (btn) {
        btn.onclick = function () { setGroup(btn.getAttribute('data-perm-group-all'), true); };
      });
      $$('#modal-root [data-perm-group-none]').forEach(function (btn) {
        btn.onclick = function () { setGroup(btn.getAttribute('data-perm-group-none'), false); };
      });
      var all = $('#perm-all');
      var none = $('#perm-none');
      if (all) all.onclick = function () { boxes.forEach(function (b) { b.checked = true; }); };
      if (none) none.onclick = function () { boxes.forEach(function (b) { b.checked = false; }); };
    }

    function readPermissionSelection(root) {
      var keys = [];
      $$('[data-perm-key]', root || document).forEach(function (box) {
        if (box.checked) keys.push(box.getAttribute('data-perm-key'));
      });
      return keys;
    }

    $('#admin-add').onclick = function () { openAdminForm(null, load, permissionItems); };
    load();
  }

  /* ---------------- 数据管理（导出 / 导入 / 重置） ---------------- */

  async function pageData(main) {
    // 数据重置与导入仅超管可执行；导出与概览普通管理员（有软件配置权限）也能用
    var canDanger = isSuper();
    main.innerHTML = head('数据管理', '导出备份、导入恢复、重置业务数据；重置为高危操作，需多层确认',
      '<button id="data-export">导出备份</button>') +
      '<div class="card"><h3>当前数据概览</h3>' +
        '<div id="data-overview"><div class="loading">加载中...</div></div>' +
        '<div class="hint">重置与导入会<b>清空并覆盖业务数据</b>（社团 / 成员 / 考勤 / 请假 / 报表 / 新闻 / 申请）。' +
        '账号、权限与系统配置始终保留，不受影响。</div>' +
      '</div>' +
      (canDanger
        ? '<div class="grid cols-2">' +
            '<div class="card"><h3>导入备份</h3>' +
              '<div class="hint">选择此前导出的 JSON 备份文件，将覆盖当前业务数据。</div>' +
              '<label class="field"><span>备份文件</span><input id="data-file" type="file" accept=".json"></label>' +
              '<button id="data-import" class="danger">导入并覆盖</button>' +
            '</div>' +
            '<div class="card"><h3>重置业务数据</h3>' +
              '<div class="danger-box">重置会清空全部业务数据，操作不可撤销。<br>' +
              '如需保留现状，请先「导出备份」。</div>' +
              '<button id="data-reset" class="danger">重置为初始状态</button>' +
            '</div>' +
          '</div>'
        : '<div class="card"><div class="hint">导入与重置为高危操作，仅超级管理员可执行。' +
          '如需重置，请联系超管。</div></div>');

    async function loadOverview() {
      try {
        var data = await request('/api/webui/data-overview');
        var items = [
          ['社团', data.teams], ['成员', data.members], ['新闻活动', data.news],
          ['考勤场次', data.sessions], ['签到记录', data.records], ['请假', data.leaves],
          ['报��快照', data.reports], ['花名册', data.roster], ['已删除社团归档', data.archives]
        ];
        $('#data-overview').innerHTML = '<div class="grid cols-3">' + items.map(function (it) {
          return '<div class="stat"><div class="label">' + esc(it[0]) + '</div><div class="value">' +
            num(it[1]) + '</div></div>';
        }).join('') + '</div>' +
          '<div class="hint">另有 <b>' + num(data.accountsKept) + '</b> 个账号将被保留（不受重置影响）。</div>';
      } catch (e) {
        $('#data-overview').innerHTML = '<div class="empty">' + esc(e.message) + '</div>';
      }
    }

    $('#data-export').onclick = async function () {
      try {
        var data = await request('/api/webui/data-export');
        var blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
        var a = document.createElement('a');
        a.href = URL.createObjectURL(blob);
        a.download = '社团数据备份-' + ymd(new Date(), false) + '.json';
        a.click();
        setTimeout(function () { URL.revokeObjectURL(a.href); }, 2000);
        toast('已导出备份文件');
      } catch (e) { toast(e.message, 'err'); }
    };

    var importBtn = $('#data-import');
    if (importBtn) importBtn.onclick = function () {
      var input = $('#data-file');
      if (!input || !input.files || !input.files.length) {
        toast('请先选择备份文件', 'err');
        return;
      }
      var file = input.files[0];
      var reader = new FileReader();
      reader.onload = async function () {
        var payload;
        try {
          payload = JSON.parse(reader.result);
        } catch (e) {
          toast('备份文件格式不正确', 'err');
          return;
        }
        // 多层确认：密码 → 确认口令 → 一次性令牌 → 执行
        confirmDanger({
          title: '导入数据并覆盖',
          message: '导入会先清空当前业务数据，再按备份文件重建。此操作不可撤销，请先确认已导出当前数据。',
          requireText: '导入数据',
          confirmText: '校验密码并继续',
          action: async function () {
            var danger = await request('/api/webui/danger-token', {
              method: 'POST',
              body: { action: 'import-data', phrase: '重置数据' }
            });
            var result = await request('/api/webui/data-import', {
              method: 'POST',
              body: { token: danger.token, data: payload }
            });
            toast('导入完成：社团 ' + num(result.teams) + ' 个，成员 ' + num(result.members) + ' 名');
            loadOverview();
          }
        });
      };
      reader.readAsText(file);
    };

    var resetBtn = $('#data-reset');
    if (resetBtn) resetBtn.onclick = function () {
      confirmDanger({
        title: '重置业务数据',
        message: '这会清空全部社团、成员、考勤、请假、报表、新闻与申请记录，回到部署初始状态。' +
          '账号、权限与系统配置会保留。此操作不可撤销。',
        requireText: '重置数据',
        confirmText: '校验密码并继续',
        action: async function () {
          var danger = await request('/api/webui/danger-token', {
            method: 'POST',
            body: { action: 'reset-data', phrase: '重置数据' }
          });
          var result = await request('/api/webui/data-reset', {
            method: 'POST',
            body: { token: danger.token }
          });
          toast('业务数据已重置，账号与配置已保留');
          loadOverview();
        }
      });
    };

    loadOverview();
  }

  /* ---------------- 连接设置（只读地址 + 在线配置） ---------------- */

  async function pageAccess(main) {
    main.innerHTML = head('连接设置', '浏览器与手机客户端如何连接到当前服务端',
      '<button id="acc-refresh">重新检测地址</button>') +
      '<div id="access-full"><div class="loading">读取连接地址...</div></div>' +
      '<div class="grid cols-2">' +
        '<div class="card"><h3>对外连接配置（保存即生效）</h3>' +
          '<div id="access-form" class="access-form"><div class="loading">加载配置...</div></div></div>' +
        '<div class="card"><h3>端口与监听（改动需重启）</h3>' +
          '<div id="access-static"><div class="loading">加载...</div></div></div>' +
      '</div>';

    var refreshBtn = $('#acc-refresh');
    if (refreshBtn) refreshBtn.onclick = function () { loadAccessInfo(); loadAccessConfig(); };
    await loadAccessInfo();
    await loadAccessConfig();
  }

  function listRowsHtml(values, placeholder) {
    var list = (values && values.length) ? values : [''];
    return list.map(function (v) {
      return '<div class="access-list-item"><input class="acc-list-input" value="' + esc(v || '') +
        '" placeholder="' + esc(placeholder) + '">' +
        '<button type="button" class="remove" data-acc-remove="1">移除</button></div>';
    }).join('');
  }

  function bindListBox(containerId, placeholder) {
    var box = $(containerId);
    if (!box) return;
    box.addEventListener('click', function (e) {
      var btn = e.target.closest('[data-acc-remove]');
      if (!btn) return;
      var row = btn.closest('.access-list-item');
      if (row) row.parentNode.removeChild(row);
    });
    box.setAttribute('data-placeholder', placeholder);
  }

  function addListRow(containerId) {
    var box = $(containerId);
    if (!box) return;
    var placeholder = box.getAttribute('data-placeholder') || '';
    var wrap = document.createElement('div');
    wrap.innerHTML = listRowsHtml([''], placeholder);
    box.appendChild(wrap.firstChild);
  }

  function readListValues(containerId) {
    return $$(containerId + ' .acc-list-input').map(function (input) {
      return (input.value || '').trim();
    }).filter(function (v) { return v.length > 0; });
  }

  async function loadAccessConfig() {
    var box = $('#access-form');
    var staticBox = $('#access-static');
    if (!box) return;
    var cfg;
    try {
      cfg = await request('/api/webui/access-config');
    } catch (e) {
      box.innerHTML = '<div class="empty">读取配置失败：' + esc(e.message) + '</div>';
      if (staticBox) staticBox.innerHTML = '<div class="hint">端口信息读取失败</div>';
      return;
    }

    box.innerHTML =
      '<label class="field"><span>公网访问地址（域名或公网 IP，需带 http:// 或 https://）</span>' +
        '<input id="acc-public" value="' + esc(cfg.publicBaseUrl || '') + '" placeholder="https://club.example.com"></label>' +
      '<div class="hint">保存后客户端与浏览器都用这个地址访问；建议在前面挂 HTTPS 反向代理。' +
        (cfg.publicBaseUrlSource === 'db' ? ' 当前来自页面配置。' : cfg.publicBaseUrlSource === 'yml' ? ' 当前来自启动脚本。' : '') +
      '</div>' +
      '<div class="field-label"><span>对外展示的 IP（多网卡时手动指定，留空则自动探测）</span>' +
        '<button type="button" class="small" id="acc-add-ip">添加一项</button></div>' +
      '<div id="acc-ips">' + listRowsHtml(cfg.advertiseIps || [], '192.168.1.10') + '</div>' +
      '<div class="field-label"><span>允许跨域访问的来源</span>' +
        '<button type="button" class="small" id="acc-add-origin">添加一项</button></div>' +
      '<div id="acc-origins">' + listRowsHtml(cfg.corsOrigins || [], 'https://club.example.com') + '</div>' +
      '<div class="actions-row">' +
        '<button class="primary" id="acc-save">保存并生效</button>' +
        '<button id="acc-check">连接自检</button>' +
        '<span class="hint" id="acc-check-result"></span>' +
      '</div>';

    bindListBox('#acc-ips', '192.168.1.10');
    bindListBox('#acc-origins', 'https://club.example.com');
    $('#acc-add-ip').onclick = function () { addListRow('#acc-ips'); };
    $('#acc-add-origin').onclick = function () { addListRow('#acc-origins'); };
    $('#acc-save').onclick = async function () {
      var btn = this;
      btn.disabled = true;
      try {
        await request('/api/webui/access-config', {
          method: 'PUT',
          body: {
            publicBaseUrl: ($('#acc-public').value || '').trim(),
            advertiseIps: readListValues('#acc-ips'),
            corsOrigins: readListValues('#acc-origins')
          }
        });
        toast('已保存并生效');
        await loadAccessInfo();
        await loadAccessConfig();
      } catch (e) {
        toast(e.message, 'err');
      } finally {
        btn.disabled = false;
      }
    };
    $('#acc-check').onclick = async function () {
      var out = $('#acc-check-result');
      var btn = this;
      btn.disabled = true;
      out.textContent = '检测中...';
      try {
        var r = await request('/api/webui/access-check', { method: 'POST' });
        out.textContent = r && r.ok
          ? ('可达 · HTTP ' + r.status + ' · ' + r.elapsedMs + 'ms · ' + r.url)
          : ('不可达：' + ((r && r.error) || '未知原因'));
      } catch (e) {
        out.textContent = '检测失败：' + e.message;
      } finally {
        btn.disabled = false;
      }
    };

    if (staticBox) {
      staticBox.innerHTML =
        '<div class="kv">' +
          '<span class="k">服务端版本</span><span class="v">' + esc(cfg.version || '-') + '</span>' +
          '<span class="k">监听地址</span><span class="v">' + esc(cfg.bindAddress || '-') + ':' + esc(cfg.port || '-') + '</span>' +
        '</div>' +
        '<div class="hint">改端口/监听地址：编辑启动脚本里的 <code>PORT</code>、<code>BIND_ADDRESS</code> 后重启服务端，页面不能在线改。</div>' +
        '<div class="hint">公网开放三步：云服务器安全组放行端口 → 配 HTTPS 反向代理 → 上方填公网域名后点「连接自检」。</div>' +
        '<div class="hint">局域网访问：服务端监听 <code>0.0.0.0</code>，手机与电脑在同一 WiFi 时，客户端填上方局域网地址即可。</div>';
    }
  }

  /* ---------------- boot ---------------- */

  document.addEventListener('click', async function (e) {
    var btn = e.target.closest('[data-copy]');
    if (!btn) return;
    var text = btn.getAttribute('data-copy') || '';
    if (!text) return;
    try {
      if (navigator.clipboard && navigator.clipboard.writeText) {
        await navigator.clipboard.writeText(text);
      } else {
        var ta = document.createElement('textarea');
        ta.value = text;
        document.body.appendChild(ta);
        ta.select();
        document.execCommand('copy');
        document.body.removeChild(ta);
      }
      toast('已复制：' + text);
    } catch (err) {
      toast('复制失败，请手动选择', 'err');
    }
  });

  window.addEventListener('hashchange', function () { renderApp(); });
  renderApp();
})();
