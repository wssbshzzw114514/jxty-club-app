/* 校园社团管理服务端内置 WebUI（v1.6）。
 * 单页应用，不依赖外部 CDN；直接由 Spring Boot 静态资源提供。
 * 定位：超级管理员 / 子管理员的后台工作台，功能与客户端管理员端对齐。
 * 注意：本工作台只保留管理员账号登录，学生核验登录由手机客户端完成。 */
(function () {
  'use strict';

  var TOKEN_KEY = 'club_webui_token';
  var USER_KEY = 'club_webui_user';
  var NEWS_DRAFT_KEY = 'club_webui_news_draft_';

  /* ---------------- 明暗双主题（方案 C，见 08 §5 / 09 §3） ----------------
   * 只改根元素 data-theme 与按钮当前态，不重建 DOM、不改任何业务数据。
   * 首帧主题由 index.html <head> 内的同步脚本设定（防闪烁），这里读取同一记忆值。
   */
  var THEME_KEY = 'club-theme';

  function currentTheme() {
    var t = 'light';
    try { t = localStorage.getItem(THEME_KEY) || 'light'; } catch (e) {}
    return t === 'dark' ? 'dark' : 'light';
  }

  function applyTheme(theme) {
    var t = theme === 'dark' ? 'dark' : 'light';
    document.documentElement.setAttribute('data-theme', t);
    var meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute('content', t === 'dark' ? '#0C1725' : '#F7F4ED');
  }

  /** 外观分段控件：文案「外观：浅色 | 深色」，高亮当前态（09 §3 S3/S4） */
  function themeSwitchHtml() {
    return '<div class="theme-seg" role="group" aria-label="外观主题切换">' +
      '<span class="tl">外观</span>' +
      '<button type="button" data-theme-set="light" aria-pressed="true">浅色</button>' +
      '<button type="button" data-theme-set="dark" aria-pressed="false">深色</button>' +
      '</div>';
  }

  /** 刷新所有外观控件的当前态（renderLogin / renderApp 重建 DOM 后都要调用） */
  function refreshThemeControls() {
    var cur = currentTheme();
    $$('[data-theme-set]').forEach(function (btn) {
      var on = btn.getAttribute('data-theme-set') === cur;
      btn.classList.toggle('on', on);
      btn.setAttribute('aria-pressed', on ? 'true' : 'false');
    });
  }

  /** 在 renderLogin / renderApp 内部绑定，事件跟随重建后的 DOM */
  function bindThemeSwitch() {
    $$('[data-theme-set]').forEach(function (btn) {
      btn.onclick = function () {
        var t = btn.getAttribute('data-theme-set') === 'dark' ? 'dark' : 'light';
        applyTheme(t);
        try { localStorage.setItem(THEME_KEY, t); } catch (e) {}
        refreshThemeControls();
        toast('已切换到' + (t === 'dark' ? '深色' : '浅色') + '主题');
      };
    });
    refreshThemeControls();
  }

  var state = {
    token: localStorage.getItem(TOKEN_KEY) || '',
    user: readJson(localStorage.getItem(USER_KEY), null),
    access: null,
    categories: null,
    teams: null,
    newsEditor: null
  };

  /**
   * 侧边栏菜单（v2.0 · 按用户任务重排，见 02-体验与信息架构规范 §1.3/§1.4）
   *
   * <p>五组任务导向分组，高频前置、运维下沉：工作台 / 社团运营 / 学生与考勤 /
   * 人员与权限 / 系统与运维。所有 route id 一律保持不变（兼容旧书签与测试）。
   * <ul>
   *   <li>工作台 —— 概览、待办审批（从社团运营提升）、消息通知（原「我的通知」）</li>
   *   <li>社团运营 —— 社团管理、新闻活动（编辑内容为 hidden 子态）</li>
   *   <li>学生与考勤 —— 考勤管理（提到首位）、花名册、毕业归档、考勤报表</li>
   *   <li>人员与权限 —— 教师、社长、管理员</li>
   *   <li>系统与运维 —— 系统配置、连接设置、操作日志、数据管理（下沉末位）</li>
   * </ul>
   * 分组可折叠（记忆在 localStorage），当前页所在分组恒展开。
   */
  var NAV = [
    // ① 工作台：审批与通知同组，高频审批前置
    { id: 'dashboard', label: '概览', icon: 'grid', group: '工作台' },
    { id: 'applications', label: '待办审批', icon: 'inbox', group: '工作台', admin: true },
    { id: 'notifications', label: '消息通知', icon: 'bell', group: '工作台' },

    // ② 社团运营：编辑内容保持 hidden，作为 news 子态
    { id: 'teams', label: '社团管理', icon: 'flag', group: '社团运营' },
    { id: 'news', label: '新闻活动', icon: 'news', group: '社团运营' },
    { id: 'news-editor', label: '编辑内容', icon: 'news', group: '社团运营', hidden: true, admin: true },

    // ③ 学生与考勤：考勤管理提到首位
    { id: 'attendance', label: '考勤管理', icon: 'check', group: '学生与考勤' },
    { id: 'roster', label: '学生花名册', icon: 'users', group: '学生与考勤', admin: true },
    { id: 'graduates', label: '毕业归档', icon: 'archive', group: '学生与考勤', admin: true },
    { id: 'reports', label: '考勤报表', icon: 'chart', group: '学生与考勤', admin: true },

    // ④ 人员与权限
    { id: 'teachers', label: '教师管理', icon: 'teacher', group: '人员与权限', admin: true },
    { id: 'presidents', label: '社长管理', icon: 'star', group: '人员与权限', admin: true },
    { id: 'admins', label: '管理员账号', icon: 'shield', group: '人员与权限', superOnly: true },

    // ⑤ 系统与运维：连接设置前移、数据管理下沉末位
    { id: 'config', label: '系统配置', icon: 'sliders', group: '系统与运维', admin: true },
    { id: 'access', label: '连接设置', icon: 'plug', group: '系统与运维' },
    { id: 'audit', label: '操作日志', icon: 'clock', group: '系统与运维', admin: true },
    { id: 'data', label: '数据管理', icon: 'database', group: '系统与运维', admin: true }
  ];

  /** 侧边栏图标（16x16 线性 SVG，跟随文字颜色，不依赖图标字体/CDN） */
  var NAV_ICONS = {
    grid: '<rect x="3" y="3" width="7" height="7" rx="1.6"/><rect x="14" y="3" width="7" height="7" rx="1.6"/>' +
      '<rect x="3" y="14" width="7" height="7" rx="1.6"/><rect x="14" y="14" width="7" height="7" rx="1.6"/>',
    bell: '<path d="M18 8a6 6 0 1 0-12 0c0 7-3 9-3 9h18s-3-2-3-9"/><path d="M13.7 21a2 2 0 0 1-3.4 0"/>',
    flag: '<path d="M4 22V4"/><path d="M4 4h13l-2 4 2 4H4"/>',
    news: '<path d="M4 5h11a2 2 0 0 1 2 2v12H6a2 2 0 0 1-2-2z"/>' +
      '<path d="M17 8h2a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2"/><path d="M7 9.5h6M7 13h6"/>',
    inbox: '<path d="M3 12h5l2 3h4l2-3h5"/><path d="M5 5h14l2 7v7H3v-7z"/>',
    users: '<path d="M16 20v-2a4 4 0 0 0-4-4H7a4 4 0 0 0-4 4v2"/><circle cx="9.5" cy="7" r="3.5"/>' +
      '<path d="M17 4.6a3.5 3.5 0 0 1 0 6.8"/><path d="M21 20v-2a4 4 0 0 0-3-3.8"/>',
    check: '<path d="M9 11.5l3 3 8-8"/><path d="M20 12.5V18a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h8"/>',
    chart: '<path d="M4 20V11M10 20V4M16 20v-6"/><path d="M22 20H2"/>',
    teacher: '<path d="M3 7.5L12 3l9 4.5-9 4.5z"/><path d="M7 10v5.5c0 1.7 2.2 3 5 3s5-1.3 5-3V10"/>',
    star: '<path d="M12 3.5l2.6 5.4 5.9.9-4.3 4.2 1 5.9L12 17.1l-5.2 2.8 1-5.9-4.3-4.2 5.9-.9z"/>',
    shield: '<path d="M12 3l8 3v6c0 5-3.4 8.2-8 9-4.6-.8-8-4-8-9V6z"/><path d="M9 12l2 2 4-4"/>',
    sliders: '<path d="M4 7h9M17 7h3M4 12h3M11 12h9M4 17h9M17 17h3"/>' +
      '<circle cx="15" cy="7" r="2"/><circle cx="9" cy="12" r="2"/><circle cx="15" cy="17" r="2"/>',
    database: '<ellipse cx="12" cy="6" rx="8" ry="3"/>' +
      '<path d="M4 6v6c0 1.7 3.6 3 8 3s8-1.3 8-3V6"/><path d="M4 12v6c0 1.7 3.6 3 8 3s8-1.3 8-3v-6"/>',
    clock: '<circle cx="12" cy="12" r="8.5"/><path d="M12 7v5.3l3.3 2"/>',
    archive: '<path d="M3 4h18v5H3z"/><path d="M5 9v11h14V9"/><path d="M10 13h4"/>',
    plug: '<path d="M9 3v6M15 3v6"/><path d="M6 9h12v3.5a6 6 0 0 1-12 0z"/><path d="M12 18.5V22"/>'
  };

  function navIcon(name) {
    var path = NAV_ICONS[name] || NAV_ICONS.grid;
    return '<svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" ' +
      'stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">' + path + '</svg>';
  }

  // v1.13：角色统一用「成员 / 社长 / 老师」三个短词 + 彩色徽标，不再换行挤成一团。
  // role=1（旧「社团管理员」）已废除，平台管理员不参与社团活动。
  var ROLE_NAME = { '0': '成员', '2': '社长', '3': '老师' };

  function roleBadge(role) {
    var code = Number(role);
    if (code === 2) return '<span class="badge role-president">社长</span>';
    if (code === 3) return '<span class="badge role-teacher">老师</span>';
    return '<span class="badge role-member">成员</span>';
  }

  /** 悬浮解释：给「看不懂这是干嘛的」按钮/下拉/表头补一句人话（v1.13） */
  function helpTip(text) {
    return '<span class="help-tip" tabindex="0" role="note" data-tip="' + esc(text) +
      '" aria-label="' + esc(text) + '">?</span>';
  }

  function titleAttr(text) {
    return ' title="' + esc(text) + '"';
  }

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

  /**
   * 把 Blob 存成本地文件（浏览器下载）
   *
   * @param {Blob} blob 文件内容
   * @param {string} filename 文件名
   */
  function saveBlob(blob, filename) {
    var a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = filename || 'download';
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    setTimeout(function () { URL.revokeObjectURL(a.href); }, 60000);
  }

  /**
   * 把二维数组存成 CSV（带 BOM，Excel 直接双击不乱码）
   *
   * @param {Array<Array>} rows 首行为表头
   * @param {string} filename 文件名（自动补 .csv）
   */
  function saveCsv(rows, filename) {
    var lines = rows.map(function (row) {
      return row.map(function (cell) {
        var text = cell === null || cell === undefined ? '' : String(cell);
        // 防 CSV 公式注入：以 = + - @ Tab CR 开头的单元格前置单引号，避免 Excel 当公式执行
        if (/^[=+\-@\t\r]/.test(text)) text = "'" + text;
        return /[",\r\n]/.test(text) ? '"' + text.replace(/"/g, '""') + '"' : text;
      }).join(',');
    });
    var blob = new Blob(['\uFEFF' + lines.join('\r\n')], { type: 'text/csv;charset=utf-8' });
    saveBlob(blob, (filename || '导出') + '.csv');
  }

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

  /** HTTP 状态码 → 普通师生看得懂的说明（不暴露英文与堆栈） */
  function httpErrorText(status) {
    if (status === 401) return '登录已过期，请重新登录';
    if (status === 403) return '没有权限执行这个操作，请联系超级管理员';
    if (status === 404) return '请求的功能不存在，可能是服务端已更新，请刷新页面（Ctrl+F5）后重试';
    if (status === 413) return '文件太大了，请压缩或拆分后再上传';
    if (status === 429) return '操作太频繁了，请稍等一会儿再试';
    if (status >= 500) return '服务器处理失败（' + status + '），请稍后重试或联系管理员';
    return '操作未成功（' + status + '），请稍后重试';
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

    if (!response.ok) {
      if (response.status === 401) logout(true);
      throw new Error(httpErrorText(response.status));
    }

    var type = response.headers.get('content-type') || '';
    if (type.indexOf('application/json') < 0) return await response.text();

    var json = await response.json();
    if (json.code !== 200) {
      if (json.code === 401) logout(true);
      throw new Error(json.msg || '操作未成功，请稍后重试');
    }
    return json.data;
  }

  /** 写操作防重入：点击后立即禁用按钮，异步结束（成功或失败）再恢复 */
  async function withBusy(btn, action) {
    if (!btn || btn.disabled) return;
    btn.disabled = true;
    try {
      return await action();
    } finally {
      btn.disabled = false;
    }
  }

  function toast(message, kind) {
    var root = $('#toast-root');
    if (!root) return;
    // 去重：同一条提示 800ms 内重复触发（连点保存、批量失败）不再叠一屏
    var now = Date.now();
    var key = (kind || 'ok') + '|' + message;
    if (toast._last && toast._last.key === key && now - toast._last.at < 800) return;
    toast._last = { key: key, at: now };
    var el = document.createElement('div');
    el.className = 'toast ' + (kind || 'ok');
    el.textContent = message;
    root.appendChild(el);
    setTimeout(function () {
      el.style.opacity = '0';
      setTimeout(function () { if (el.parentNode) el.parentNode.removeChild(el); }, 200);
    }, 3200);
  }

  var modalSeq = 0;
  var pagerSeq = 0;
  /* 集中式弹窗栈：支持嵌套 / 串行关闭，#modal-root 始终只挂载栈顶那一扇，
   * 下层弹窗连同事件监听与输入值暂存在栈条目的 dom 中，既有全局选择器
   * （#modal-confirm / #danger-error / #modal-root [data-*] 等）仍只命中栈顶。 */
  var modalStack = [];

  function topModal() { return modalStack.length ? modalStack[modalStack.length - 1] : null; }
  function hasModalSeq(seq) {
    for (var i = 0; i < modalStack.length; i++) if (modalStack[i].seq === seq) return true;
    return false;
  }
  /** 校验异步回调返回时目标弹窗是否仍是栈顶（防延迟回调误关下层弹窗） */
  function modalStillActive(seq) { var top = topModal(); return !!(top && top.seq === seq); }

  /** 锁定栈顶弹窗的关闭 / 取消 / 确认按钮与遮罩 */
  function setLocked(locked) {
    var top = topModal();
    if (!top) return;
    top.locked = !!locked;
    top.closeBtn.disabled = !!locked;
    if (top.cancelBtn) top.cancelBtn.disabled = !!locked;
    top.confirmBtn.disabled = !!locked;
    top.maskEl.dataset.locked = locked ? '1' : '';
  }

  function mountModalDom(entry) {
    var root = $('#modal-root');
    if (!root) return;
    root.innerHTML = '';
    if (entry && entry.dom) {
      while (entry.dom.firstChild) root.appendChild(entry.dom.firstChild);
    }
    if (entry && typeof entry.onRestore === 'function') entry.onRestore();
  }

  function detachModalDom(root) {
    var frag = document.createDocumentFragment();
    if (root) while (root.firstChild) frag.appendChild(root.firstChild);
    return frag;
  }

  /** 按 seq 精确移除一扇弹窗；若移除的是栈顶则恢复下层 DOM */
  function closeModalSeq(seq) {
    var idx = -1;
    for (var i = 0; i < modalStack.length; i++) {
      if (modalStack[i].seq === seq) { idx = i; break; }
    }
    if (idx < 0) return;
    modalStack.splice(idx, 1);
    modalSeq++;
    if (idx === modalStack.length) mountModalDom(topModal());
  }

  /** 只关闭栈顶一扇并出栈 */
  function closeModal() {
    var top = topModal();
    if (top) closeModalSeq(top.seq);
  }

  /** 清空全部弹窗（登出 / 路由切换 / 重渲染） */
  function closeAllModals() {
    modalStack.length = 0;
    modalSeq++;
    var root = $('#modal-root');
    if (root) root.innerHTML = '';
  }

  // Escape 只作用于栈顶，且栈顶锁定时不关闭
  document.addEventListener('keydown', function (e) {
    if (e.key !== 'Escape' && e.key !== 'Esc') return;
    var top = topModal();
    if (!top || top.locked) return;
    closeModal();
  });

  /**
   * 打开弹窗并压入弹窗栈；提交期间锁定取消 / 关闭 / 遮罩，防止重复提交。
   *
   * @param {string}   title       标题
   * @param {string}   bodyHtml    弹窗内容
   * @param {Function} onConfirm   确认回调，返回 false 表示保持弹窗打开
   * @param {string}   confirmText 确认按钮文案
   * @param {Function} [onReady]   弹窗渲染完成后回调，参数为 #modal-root
   * @param {boolean}  [danger]    确认按钮是否使用危险红色样式
   * @param {boolean}  [replace]   替换栈顶（同一弹窗重绘），不额外压栈
   */
  function openModal(title, bodyHtml, onConfirm, confirmText, onReady, danger, replace) {
    var root = $('#modal-root');
    // v1.11.1：同一弹窗重绘（例如考勤名单里点一次「迟到」就重新拉数据）时保留滚动位置。
    // 之前每次 root.innerHTML 重置，管理员点到底部的人后会瞬间跳回顶部，验收要反复滚，很难用。
    var oldBody = $('.modal-body', root);
    var scrollTop = oldBody ? oldBody.scrollTop : 0;
    if (replace && topModal()) closeModal();
    var prev = topModal();
    if (prev) {
      // 下层弹窗可能刚在提交回调里被锁定，恢复时应回到可交互状态
      prev.locked = false;
      prev.maskEl.dataset.locked = '';
      prev.closeBtn.disabled = false;
      if (prev.cancelBtn) prev.cancelBtn.disabled = false;
      prev.confirmBtn.disabled = false;
      prev.dom = detachModalDom(root);
    }
    var seq = ++modalSeq;
    // 只读弹窗（详情 / 查看）不需要「取消」，否则底部会同时出现"取消""关闭"两个按钮
    var viewOnly = ['关闭', '知道了', '返回'].indexOf(confirmText || '') >= 0;
    root.innerHTML =
      '<div class="modal-mask">' +
        '<div class="modal" role="dialog" aria-modal="true">' +
          '<div class="modal-head"><h3>' + esc(title) + '</h3><button class="modal-close" aria-label="关闭">&times;</button></div>' +
          '<div class="modal-body">' + bodyHtml + '</div>' +
          '<div class="modal-foot">' +
            '<span id="modal-foot-extra" class="modal-foot-extra"></span>' +
            (viewOnly ? '' : '<button id="modal-cancel">取消</button>') +
            '<button id="modal-confirm" class="primary' + (danger ? ' danger' : '') + '">' + esc(confirmText || '保存') + '</button>' +
          '</div>' +
        '</div>' +
      '</div>';
    if (scrollTop > 0) {
      var newBody = $('.modal-body', root);
      if (newBody) newBody.scrollTop = scrollTop;
    }

    var maskEl = $('.modal-mask', root);
    var closeBtn = $('.modal-close', root);
    var cancelBtn = $('#modal-cancel', root);
    var confirmBtn = $('#modal-confirm', root);
    var entry = {
      seq: seq, title: title, onConfirm: onConfirm, confirmText: confirmText || '保存',
      onReady: onReady, danger: !!danger, locked: false,
      maskEl: maskEl, closeBtn: closeBtn, cancelBtn: cancelBtn, confirmBtn: confirmBtn,
      bodyEl: $('.modal-body', root), dom: null, onRestore: null
    };
    modalStack.push(entry);
    function tryClose() {
      if (!modalStillActive(seq) || entry.locked) return;
      closeModal();
    }
    closeBtn.onclick = tryClose;
    if (cancelBtn) cancelBtn.onclick = tryClose;
    // v1.12：弹窗内所有输入框统一关闭浏览器自动填充（Edge 等会对含密码框的表单弹「保存密码」，
    // 普通框也会弹地址/账号填充），统一注入 autocomplete="off"（已有显式值的不覆盖）。
    $$('input:not([autocomplete]), select:not([autocomplete]), textarea:not([autocomplete])', root)
      .forEach(function (el) { el.setAttribute('autocomplete', 'off'); });
    maskEl.addEventListener('click', function (e) {
      if (e.target === maskEl) tryClose();
    });
    confirmBtn.onclick = async function () {
      if (!modalStillActive(seq) || confirmBtn.disabled) return;
      setLocked(true);
      try {
        var keepOpen = await onConfirm(root);
        // onConfirm 内部可能又压入一扇弹窗（如发起考勤 → 展示签到码），
        // 按 seq 精确移除本扇，不误关新弹窗也不留幽灵弹窗。
        if (keepOpen !== false && hasModalSeq(seq)) closeModalSeq(seq);
      } catch (e) {
        if (!modalStillActive(seq)) return;
        toast(e.message || '操作失败', 'err');
      } finally {
        if (modalStillActive(seq)) setLocked(false);
      }
    };
    if (typeof onReady === 'function') onReady(root);
  }

  function fieldHtml(field, value) {
    var v = value === undefined || value === null ? '' : String(value);
    var required = field.required ? ' required' : '';
    // 所有表单控件设置长度上限，避免超长文本写库失败或撑破页面
    var maxLen = field.maxlength || (field.type === 'textarea' ? 20000
      : (field.type === 'password' ? 128 : 200));
    var maxAttr = ' maxlength="' + maxLen + '"';
    var label = '<span>' + esc(field.label) + (field.required ? ' *' : '') +
      (field.help ? helpTip(field.help) : '') + '</span>';
    if (field.type === 'textarea') {
      return '<label class="field">' + label + '<textarea name="' + esc(field.name) + '"' + required + maxAttr +
        ' placeholder="' + esc(field.placeholder || '') + '">' + esc(v) + '</textarea></label>';
    }
    if (field.type === 'select' || field.type === 'select-number' || field.type === 'category') {
      var options = (field.options || []).map(function (opt) {
        var selected = String(opt.value) === v ? ' selected' : '';
        return '<option value="' + esc(opt.value) + '"' + selected + '>' + esc(opt.label) + '</option>';
      }).join('');
      var selectHtml = '<label class="field">' + label + '<select name="' + esc(field.name) + '"' + required + '>' +
        options + '</select></label>';
      if (field.type !== 'category') return selectHtml;
      // v1.12.2：分类可在同一弹窗里直接增删，不跳走、不丢已填内容
      return selectHtml +
        '<div style="display:flex;justify-content:flex-end;margin-top:-4px">' +
          '<button type="button" class="small" data-cat-toggle>管理分类</button></div>' +
        '<div data-cat-panel hidden style="margin:8px 0;padding:8px;border:1px solid rgba(255,255,255,.14);border-radius:6px">' +
          '<div class="row-inline"><input data-cat-name maxlength="50" placeholder="新分类名称">' +
            '<button type="button" class="small primary" data-cat-add>添加</button></div>' +
          '<div class="check-list" data-cat-list style="max-height:200px;overflow:auto;margin-top:8px"></div>' +
        '</div>';
    }
    if (field.type === 'teacher') {
      // v1.12.2：指导老师必须是已存在的教师账号；点「选择教师」就地列出可选账号
      return '<label class="field">' + label + '<input type="text" name="' + esc(field.name) + '" value="' + esc(v) + '"' +
        required + maxAttr + ' placeholder="输入教师姓名，或点右侧选择"></label>' +
        '<div style="display:flex;justify-content:flex-end;margin-top:-4px">' +
          '<button type="button" class="small" data-teacher-toggle>选择教师</button></div>' +
        '<div data-teacher-panel hidden style="margin:8px 0;padding:8px;border:1px solid rgba(255,255,255,.14);border-radius:6px">' +
          '<div class="row-inline"><input data-teacher-keyword maxlength="50" placeholder="姓名 / 账号 / 手机号">' +
            '<button type="button" class="small" data-teacher-search>查询</button></div>' +
          '<div class="check-list" data-teacher-list style="max-height:220px;overflow:auto;margin-top:8px"></div>' +
        '</div>';
    }
    var inputType = field.type === 'password' ? 'password'
      : (field.type === 'number' ? 'number'
      : (field.type === 'date' ? 'date' : 'text'));
    return '<label class="field">' + label + '<input type="' + inputType + '" name="' + esc(field.name) +
      '" value="' + esc(v) + '"' + required + maxAttr + ' placeholder="' + esc(field.placeholder || '') + '"></label>';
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

  function openFormModal(title, fields, initial, submit, onReady) {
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
    if (typeof onReady === 'function') onReady($('#modal-root'));
  }

  /**
   * 多社团勾选弹窗（v1.10）
   *
   * <p>教师绑定社团、社长任命都需要「一个账号对应多个社团」，
   * 原来的单下拉做不到回显也做不到多选，这里统一用复选框列表。
   *
   * @param {string} title    弹窗标题
   * @param {Array}  teams    [{id,name}]
   * @param {Array}  checked  已勾选的 teamId 数组
   * @param {Function} submit 收到勾选后的 teamId 数组，返回 Promise
   */
  function openTeamPicker(title, teams, checked, submit) {
    var selected = {};
    (checked || []).forEach(function (id) { selected[String(id)] = true; });
    var body = '<div class="hint inline">可多选：一个账号可以同时负责多个社团；取消勾选即解除该社团的绑定。</div>' +
      '<div class="check-list" id="tp-list">' +
        ((teams || []).length
          ? teams.map(function (t) {
              return '<label class="check-item"><input type="checkbox" value="' + esc(t.id) + '"' +
                (selected[String(t.id)] ? ' checked' : '') + '><span>' + esc(t.name) + '</span></label>';
            }).join('')
          : '<div class="empty">还没有社团，请先在「社团管理」里创建</div>') +
      '</div>' +
      '<div class="hint" id="tp-count"></div>';
    openModal(title, body, async function (root) {
      var ids = $$('#tp-list input[type=checkbox]', root).filter(function (el) { return el.checked; })
        .map(function (el) { return Number(el.value); });
      await submit(ids);
      return true;
    }, '保存');
    var list = $('#tp-list');
    var count = $('#tp-count');
    function sync() {
      if (!count || !list) return;
      var n = $$('input[type=checkbox]', list).filter(function (el) { return el.checked; }).length;
      count.textContent = n ? ('已选 ' + n + ' 个社团') : '当前未绑定任何社团';
    }
    if (list) list.addEventListener('change', sync);
    sync();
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
          '<input id="danger-text" maxlength="200" autocomplete="off" placeholder="' + esc(needText) + '"></label>'
        : '') +
      '<label class="field"><span>当前管理员密码</span>' +
      '<input id="danger-password" type="password" maxlength="128" autocomplete="new-password" placeholder="请输入当前登录账号的密码"></label>' +
      '<div id="danger-error" class="hint danger-error" hidden></div>' +
      '<div class="hint">密码校验通过后立即执行，执行后无法恢复。</div>';

    var textInput, pwdInput, confirmBtn, modalMask, errBox;
    function clearError() {
      if (errBox) { errBox.textContent = ''; errBox.hidden = true; }
    }
    function showError(msg) {
      if (errBox) { errBox.textContent = msg; errBox.hidden = false; }
    }
    function sync() {
      if (!confirmBtn || !modalStillActive(seq)) return;
      // 提交锁生效期间（取消/关闭/遮罩已锁定）不得被输入事件重新启用确认按钮
      if (modalMask && modalMask.dataset.locked === '1') { confirmBtn.disabled = true; return; }
      var okText = !needText || (textInput && textInput.value.trim() === needText);
      var okPwd = !!(pwdInput && pwdInput.value);
      confirmBtn.disabled = !(okText && okPwd);
    }

    function keepOpen() {
      // openModal 的 finally 会在 onConfirm 返回后解锁按钮，故下一帧再按输入态同步禁用状态
      setTimeout(sync, 0);
      return false;
    }

    openModal(opts.title || '危险操作确认', body, async function (root) {
      clearError();
      var typed = needText ? ((textInput.value || '').trim()) : '';
      if (needText && typed !== needText) {
        showError('请输入完整的「' + needText + '」以确认');
        return keepOpen();
      }
      var pwd = pwdInput.value || '';
      if (!pwd) {
        showError('请输入管理员密码');
        pwdInput.focus();
        return keepOpen();
      }
      // v1.14 P1-03：密码校验成功后服务端返回一次性凭据，后续高危动作必须携带
      try {
        state.passwordProof = (await request('/api/user/verify-password', {
          method: 'POST', body: { password: pwd }
        })).proof || '';
      } catch (e) {
        showError((e && e.message) || '密码不正确，请重新输入');
        pwdInput.value = '';
        pwdInput.focus();
        return keepOpen();
      }
      await opts.action(state.passwordProof);
      return true;
    }, opts.confirmText || '确认执行', undefined, true);

    textInput = $('#danger-text');
    pwdInput = $('#danger-password');
    confirmBtn = $('#modal-confirm');
    errBox = $('#danger-error');
    modalMask = $('.modal-mask');
    var seq = modalSeq;
    var entry = topModal();
    if (entry) entry.onRestore = sync;
    if (textInput) textInput.addEventListener('input', function () { clearError(); sync(); });
    if (pwdInput) pwdInput.addEventListener('input', function () { clearError(); sync(); });
    sync();
    var first = textInput || pwdInput;
    if (first) setTimeout(function () { if (modalStillActive(seq) && first.isConnected) first.focus(); }, 60);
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
    var seq = ++pagerSeq;
    setTimeout(function () {
      // 防串页：路由切换或重新渲染后，旧的延时绑定一律作废
      if (seq !== pagerSeq) return;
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

  /**
   * 考勤名单专用状态徽标（v1.11.1）
   *
   * 不能复用 badgeForStatus：那是「启用/拒绝」这类通用状态，
   * 会把 attendance_record.status=2（迟到）显示成「拒绝 / 无效」。
   * 这里的编码和报表口径一致：1 出勤 / 2 迟到 / 3 请假 / 4 缺勤。
   */
  function attendanceBadge(status) {
    if (status === null || status === undefined) return '<span class="badge warn">未签到</span>';
    var s = Number(status);
    if (s === 1) return '<span class="badge good">出勤</span>';
    if (s === 2) return '<span class="badge warn">迟到</span>';
    if (s === 3) return '<span class="badge warn">请假</span>';
    if (s === 4) return '<span class="badge bad">缺勤</span>';
    return '<span class="badge">' + esc(status) + '</span>';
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
    var navVersion = $('#nav-version');
    if (navVersion) {
      navVersion.textContent = state.access && state.access.version
        ? '服务端 v' + state.access.version
        : '版本未知';
    }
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
          '<img class="login-logo" src="school-logo.jpg" alt="江西铜产业高级技工学校校徽">' +
          '<h1>校园社团管理</h1>' +
          '<p class="login-school">江西铜产业高级技工学校 · 服务端管理后台</p>' +
          '<p class="login-motto">厚德笃学 · 强技立身</p>' +
          '<div id="login-access"><div class="loading">正在读取服务连接地址...</div></div>' +
        '</div>' +
        '<div class="login-card">' +
          '<div class="login-theme">' + themeSwitchHtml() + '</div>' +
          '<div class="login-title">管理员登录</div>' +
          '<form id="login-form" autocomplete="off">' +
            '<label class="field"><span>用户名</span><input name="username" maxlength="64" autocomplete="off" required></label>' +
            '<label class="field"><span>密码</span><input name="password" type="password" maxlength="128" autocomplete="new-password" required></label>' +
            '<button class="primary" style="width:100%;margin-top:6px" type="submit">登录控制台</button>' +
          '</form>' +
          '<div class="hint">本后台仅供管理员使用；学生请使用手机客户端登录。首次登录后建议立即修改密码。</div>' +
        '</div>' +
      '</div></div>';

    bindThemeSwitch();

    var form = $('#login-form');
    form.onsubmit = async function (e) {
      e.preventDefault();
      var btn = $('button[type=submit]', form);
      btn.disabled = true;
      try {
        var data = await request('/api/user/login', {
          method: 'POST',
          // v1.10.2：kind=2 只认管理员账号，避免与同名教师账号混淆
          body: { username: form.username.value.trim(), password: form.password.value, kind: 2 }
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
    // 401 单点登出：并发请求同时失效时只清一次会话、只渲染一次登录页
    if (logout._pending) return logout._pending;
    logout._pending = (async function () {
      if (state.token && !silent) {
        try { await request('/api/user/logout', { method: 'POST' }); } catch (e) { /* 忽略退出接口错误 */ }
      }
      state.token = '';
      state.user = null;
      localStorage.removeItem(TOKEN_KEY);
      localStorage.removeItem(USER_KEY);
      closeAllModals();
      renderApp();
    })();
    try { return await logout._pending; } finally { logout._pending = null; }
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

  /**
   * 侧边栏折叠状态：按分组名记忆在 localStorage
   *
   * <p>只记「折叠了谁」，默认全部展开——新管理员第一次进来一眼能看到全部功能，
   * 用熟了再自己收起来。
   */
  var NAV_COLLAPSE_KEY = 'club_webui_nav_collapsed';

  function readCollapsedGroups() {
    var value = readJson(localStorage.getItem(NAV_COLLAPSE_KEY), []);
    return Array.isArray(value) ? value : [];
  }

  function navHtml(route) {
    var collapsed = readCollapsedGroups();
    var items = NAV.filter(canVisit).filter(function (item) { return !item.hidden; });

    // 按 NAV 里出现的顺序生成分组，避免分组顺序随数据变化乱跳
    var groups = [];
    items.forEach(function (item) {
      if (groups.indexOf(item.group) < 0) groups.push(item.group);
    });

    var html = '<div class="nav-scroll">';
    groups.forEach(function (group) {
      var groupItems = items.filter(function (item) { return item.group === group; });
      // 当前页所在分组强制展开，避免「点了菜单却看不见自己选中的项」
      var hasActive = groupItems.some(function (item) { return item.id === route; });
      var isCollapsed = collapsed.indexOf(group) >= 0 && !hasActive;
      html += '<section class="nav-group' + (isCollapsed ? ' is-collapsed' : '') + '" data-group="' + esc(group) + '">' +
        '<button type="button" class="nav-group-title">' +
          '<span class="nav-group-caret" aria-hidden="true">' +
            '<svg viewBox="0 0 24 24" width="12" height="12" fill="none" stroke="currentColor" ' +
            'stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="M9 6l6 6-6 6"/></svg>' +
          '</span>' +
          '<span class="nav-group-name">' + esc(group) + '</span>' +
          '<span class="nav-group-count">' + groupItems.length + '</span>' +
        '</button>' +
        '<div class="nav-group-body">' +
          groupItems.map(function (item) {
            return '<a class="nav-item' + (item.id === route ? ' active' : '') + '" href="#/' + item.id + '"' +
              ' title="' + esc(item.label) + '">' +
              '<span class="nav-icon">' + navIcon(item.icon) + '</span>' +
              '<span class="nav-label">' + esc(item.label) + '</span></a>';
          }).join('') +
        '</div>' +
      '</section>';
    });
    html += '</div>' +
      '<div class="nav-foot">' +
        '<span class="nav-foot-version" id="nav-version">v-</span>' +
      '</div>';
    return html;
  }

  /** 绑定侧边栏交互：折叠展开、移动端抽屉收起 */
  function bindSidebar() {
    $$('#sidebar .nav-group-title').forEach(function (btn) {
      btn.onclick = function () {
        var group = btn.parentNode;
        var name = group.getAttribute('data-group');
        var collapsed = readCollapsedGroups();
        var index = collapsed.indexOf(name);
        if (index >= 0) {
          collapsed.splice(index, 1);
        } else {
          collapsed.push(name);
        }
        localStorage.setItem(NAV_COLLAPSE_KEY, JSON.stringify(collapsed));
        group.classList.toggle('is-collapsed');
      };
    });

    // 移动端：点完菜单自动收起抽屉，不用再点一次「菜单」按钮
    $$('#sidebar .nav-item').forEach(function (a) {
      a.addEventListener('click', function () {
        var sidebar = $('#sidebar');
        if (sidebar) sidebar.classList.remove('open');
        closeSidebarMask();
      });
    });

    var versionBox = $('#nav-version');
    if (versionBox && state.access && state.access.version) {
      versionBox.textContent = '服务端 v' + state.access.version;
    }
  }

  function closeSidebarMask() {
    var mask = $('#sidebar-mask');
    if (mask) mask.remove();
  }

  /** 头像展示：没上传时显示姓名首字 */
  function avatarHtml(name) {
    var avatar = state.user && state.user.avatar;
    return avatar
      ? '<img src="' + esc(avatar) + '" alt="我的头像">'
      : esc(String(name || '用').slice(0, 1));
  }

  /** 登录态里不一定带头像，登录后从 /api/user/info 补一次，不打断页面渲染 */
  async function loadMyAvatar() {
    if (!state.token) return;
    try {
      var info = await request('/api/user/info');
      if (!info || !info.avatar || !state.user) return;
      state.user.avatar = info.avatar;
      localStorage.setItem(USER_KEY, JSON.stringify(state.user));
      var box = $('#avatar-btn');
      if (box) box.innerHTML = avatarHtml(state.user.nickname || state.user.username);
    } catch (e) { /* 头像读取失败不影响其它功能 */ }
  }

  /** 管理员上传自己的头像：上传图片 → 保存到当前账号 → 立即刷新顶部头像 */
  function openAvatarEditor() {
    var current = state.user && state.user.avatar;
    openModal('我的头像',
      '<div class="hint">支持 jpg / png / gif / webp，最大 2MB。上传后立即生效。</div>' +
      '<div class="avatar-preview">' + avatarHtml(state.user ? (state.user.nickname || state.user.username) : '用') + '</div>' +
      '<label class="field"><span>选择图片</span><input id="avatar-file" type="file" accept="image/*"></label>' +
      (current ? '<button type="button" class="small danger" id="avatar-clear">恢复默认头像</button>' : ''),
      async function (root) {
        var file = $('#avatar-file', root).files[0];
        if (!file) { toast('请先选择图片', 'err'); return false; }
        var fd = new FormData();
        fd.append('file', file);
        var uploaded = await request('/api/upload/avatar', { method: 'POST', body: fd });
        await request('/api/user/avatar', { method: 'PUT', body: { avatar: uploaded } });
        state.user.avatar = uploaded;
        localStorage.setItem(USER_KEY, JSON.stringify(state.user));
        var btn = $('#avatar-btn');
        if (btn) btn.innerHTML = avatarHtml(state.user.nickname || state.user.username);
        toast('头像已更新');
        return true;
      }, '上传');
    var clear = $('#avatar-clear');
    if (clear) clear.onclick = async function () {
      try {
        await request('/api/user/avatar', { method: 'PUT', body: { avatar: '' } });
        state.user.avatar = '';
        localStorage.setItem(USER_KEY, JSON.stringify(state.user));
        var btn = $('#avatar-btn');
        if (btn) btn.innerHTML = avatarHtml(state.user.nickname || state.user.username);
        closeModal();
        toast('已恢复默认头像');
      } catch (e) { toast(e.message, 'err'); }
    };
  }

  function renderApp() {
    closeAllModals();
    if (!state.token || !state.user) return renderLogin();

    var route = currentRoute();
    var allowed = NAV.filter(canVisit).some(function (n) { return n.id === route; });
    if (!allowed) route = 'dashboard';

    var name = state.user.nickname || state.user.username || '用户';
    $('#app').innerHTML =
      '<header class="topbar">' +
        '<button class="small ghost menu-toggle" id="menu-toggle" aria-label="展开菜单">' +
          '<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" ' +
          'stroke-width="2" stroke-linecap="round"><path d="M4 6h16M4 12h16M4 18h16"/></svg>' +
        '</button>' +
        '<div class="brand"><img class="brand-mark" src="school-logo.jpg" alt="校徽" title="江西铜产业高级技工学校">' +
          '<span class="brand-text">社团管理 WebUI</span></div>' +
        '<div class="conn-strip" id="conn-strip"><span class="loading">读取连接地址...</span></div>' +
        '<div class="user-area">' + themeSwitchHtml() +
        '<button class="avatar avatar-btn" id="avatar-btn" title="点击上传自己的头像">' +
        avatarHtml(name) + '</button>' +
        '<span class="name">' + esc(name) + (isSuper() ? '<em class="tag-super">超管</em>' : '') + '</span>' +
        '<button class="small" id="logout-btn">退出</button></div>' +
      '</header>' +
      '<div class="layout">' +
        '<aside class="sidebar" id="sidebar">' + navHtml(route) + '</aside>' +
        '<div class="sidebar-mask" id="sidebar-mask" hidden></div>' +
        '<main class="main" id="main"><div class="loading">正在加载...</div></main>' +
      '</div>';

    $('#logout-btn').onclick = function () { logout(false); };
    $('#avatar-btn').onclick = openAvatarEditor;
    bindThemeSwitch();
    loadMyAvatar();
    $('#menu-toggle').onclick = function () { toggleSidebar(); };
    var mask = $('#sidebar-mask');
    if (mask) mask.onclick = function () { toggleSidebar(false); };
    bindSidebar();
    loadAccessInfo();
    renderMain(route);
  }

  /**
   * 移动端抽屉开关
   *
   * @param {boolean} [force] 强制展开/收起；不传为切换
   */
  function toggleSidebar(force) {
    var sidebar = $('#sidebar');
    var mask = $('#sidebar-mask');
    if (!sidebar) return;
    var open = typeof force === 'boolean' ? force : !sidebar.classList.contains('open');
    sidebar.classList.toggle('open', open);
    if (mask) mask.hidden = !open;
  }

  function renderMain(route) {
    var main = $('#main');
    if (!main) return;
    pagerSeq++;
    main.innerHTML = '<div class="loading">正在加载...</div>';
    var pages = {
      dashboard: pageDashboard,
      teams: pageTeams,
      news: pageNews,
      'news-editor': pageNewsEditor,
      roster: pageRoster,
      graduates: pageGraduates,
      attendance: pageAttendance,
      applications: pageApplications,
      reports: pageReports,
      teachers: pageTeachers,
      presidents: pagePresidents,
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
        var classData = await request('/api/roster/admin-classes', { query: { semester: semester } });
        var classList = (classData && classData.classes) || [];
        $('#roster-card').innerHTML = '<h3>花名册分布</h3>' +
          '<div class="kv"><span class="k">当前学期</span><span class="v">' + esc(semester || '-') + '</span>' +
          '<span class="k">学生总数</span><span class="v">' + esc(num(roster.total)) + ' 人</span>' +
          '<span class="k">班级数</span><span class="v">' + esc(classList.length) + ' 个</span></div>' +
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
        ? '<button id="team-batch" title="一次填多份社团资料，批量保存">批量新增</button>' +
          '<button class="danger" id="team-batch-del" disabled title="先勾选左侧社团，再批量删除（可到已删除社团找回）">批量删除</button>' +
          '<button id="team-archived"' + titleAttr('查看已删除的社团，误删后可从这里找回') + '>已删除社团</button>' +
          '<button class="primary" id="team-add">新增社团</button>'
        : '') +
      '<div class="card"><div class="toolbar">' +
        '<label class="field"><span>名称筛选</span><input id="team-name" maxlength="100" placeholder="社团名称 / 学生社长 / 指导老师 / 地点"></label>' +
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
        // v1.13：列表里的学生社长以「社长管理」的实时成员记录为准兜底。
        // 以前详情能看到社长、列表却是「无」，管理员会以为没保存上。
        if (isAdmin() && rows.length) {
          try {
            var presidents = await request('/api/president/list', { query: { page: 1, size: 200 } });
            var presidentNames = {};
            ((presidents && presidents.records) || []).forEach(function (p) {
              if (!p.name) return;
              var key = String(p.teamId);
              presidentNames[key] = presidentNames[key] ? presidentNames[key] + '、' + p.name : p.name;
            });
            rows.forEach(function (t) {
              if (!t.studentLeader && presidentNames[String(t.id)]) {
                t.studentLeader = presidentNames[String(t.id)];
              }
            });
          } catch (e) { /* 社长列表失败时保留服务端返回的字段 */ }
        }
        var columns = ['ID', '社团名称', '分类', '学生社长', '指导老师', '地点', '创建时间', '推荐', '操作'];
        if (isAdmin()) columns.unshift('选择');
        $('#team-table').innerHTML = pageTable(
          columns, rows, function (t) {
            var acts = '<button class="small" data-act="detail" data-id="' + t.id + '">详情/成员</button>';
            if (isAdmin()) {
              acts += '<button class="small" data-act="edit" data-id="' + t.id + '">编辑</button>' +
                '<button class="small" data-act="top" data-id="' + t.id + '" title="推荐后该社社会出现在首页置顶位置">' +
                (String(t.hasTop) === '1' ? '取消推荐' : '推荐') + '</button>' +
                '<button class="small danger" data-act="delete" data-id="' + t.id + '">删除</button>';
            }
            var checkCell = isAdmin()
              ? '<td><input type="checkbox" class="team-check" data-id="' + t.id + '"></td>'
              : '';
            return '<tr>' + checkCell + '<td>' + esc(t.id) + '</td><td><a href="javascript:void(0)" data-act="detail" data-id="' + t.id + '">' +
              esc(t.name) + '</a></td><td>' + esc(categoryLabel(t.categoryId)) + '</td><td>' + esc(t.studentLeader || '无') +
              '</td><td>' + esc(t.advisor || '无') + '</td><td>' + esc(t.location || '-') + '</td><td>' + esc(fmt(t.createTime)) + '</td><td>' +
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
              return withBusy(btn, async function () {
                try {
                  await request('/api/team/' + id + '/top', { method: 'PUT' });
                  toast('已更新推荐状态');
                  load();
                } catch (e) { toast(e.message, 'err'); }
              });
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
        { name: 'categoryId', label: '分类', type: 'category', options: [{ value: '', label: '未分类' }].concat(cats.map(function (c) {
          return { value: c.value, label: c.label };
        })) },
        // v1.12.2：指导老师必须与「教师管理」里的账号一致，不存在时服务端拒绝保存
        { name: 'leader', label: '指导老师（需已有教师账号，可留空）', type: 'teacher' },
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
        state.categories = null;
        done();
      }, function (root) {
        var form = $('#modal-form', root);
        var catSelect = form.elements.categoryId;
        var catPanel = $('[data-cat-panel]', root);
        var catList = $('[data-cat-list]', root);
        var catName = $('[data-cat-name]', root);

        function fillCats(list, prefer) {
          catSelect.innerHTML = [{ value: '', label: '未分类' }].concat(list.map(function (c) {
            return { value: c.value, label: c.label };
          })).map(function (c) {
            return '<option value="' + esc(c.value) + '">' + esc(c.label) + '</option>';
          }).join('');
          var keep = list.some(function (c) { return String(c.value) === String(prefer); });
          catSelect.value = keep ? String(prefer) : '';
        }

        async function freshCats(prefer) {
          state.categories = null;
          var list = await getCategories();
          fillCats(list, prefer);
          return list;
        }

        function renderCatList(list) {
          catList.innerHTML = list.length ? list.map(function (c) {
            return '<div class="check-item"><span>' + esc(c.label) + '</span>' +
              '<button type="button" class="small danger" data-cat-del="' + esc(c.value) + '" data-cat-name="' + esc(c.label) + '">删除</button></div>';
          }).join('') : '<div class="empty">还没有自定义分类，添加一个吧</div>';
        }

        $('[data-cat-toggle]', root).onclick = function () {
          catPanel.hidden = !catPanel.hidden;
          if (!catPanel.hidden) {
            getCategories().then(renderCatList).catch(function (e) { toast(e.message, 'err'); });
          }
        };
        $('[data-cat-add]', root).onclick = async function () {
          var name = catName.value.trim();
          if (!name) return toast('请输入分类名称', 'err');
          var btn = this;
          btn.disabled = true;
          try {
            await request('/api/category', { method: 'POST', body: { name: name } });
            catName.value = '';
            var list = await freshCats(catSelect.value);
            var created = list.find(function (c) { return c.label === name; });
            if (created) catSelect.value = String(created.value);
            renderCatList(list);
            toast('分类「' + name + '」已添加');
          } catch (e) { toast(e.message, 'err'); } finally { btn.disabled = false; }
        };
        catList.onclick = async function (e) {
          var btn = e.target.closest('[data-cat-del]');
          if (!btn) return;
          var name = btn.getAttribute('data-cat-name');
          // 用原生确认：自定义 confirmAction 会替换 #modal-root，导致正在编辑的社团表单丢失
          if (!window.confirm('删除分类「' + name + '」？使用该分类的社团会改为未分类。')) return;
          withBusy(btn, async function () {
            try {
              await request('/api/category/' + encodeURIComponent(btn.getAttribute('data-cat-del')), { method: 'DELETE' });
              var list = await freshCats(catSelect.value);
              renderCatList(list);
              toast('分类「' + name + '」已删除');
            } catch (err) { toast(err.message, 'err'); }
          });
        };

        var teacherInput = form.elements.leader;
        var teacherPanel = $('[data-teacher-panel]', root);
        var teacherList = $('[data-teacher-list]', root);
        var teacherKeyword = $('[data-teacher-keyword]', root);

        async function loadTeachers() {
          teacherList.innerHTML = '<div class="loading">加载中...</div>';
          try {
            var data = await request('/api/teacher/list', {
              query: { currentPage: 1, pageSize: 200, keyword: teacherKeyword.value.trim() }
            });
            var rows = data.records || [];
            teacherList.innerHTML = rows.length ? rows.map(function (t) {
              var label = t.nickname || t.username;
              return '<button type="button" class="check-item" style="width:100%;text-align:left" ' +
                'data-teacher-pick="' + esc(label) + '"><span>' + esc(label) +
                ' <span class="hint inline">（' + esc(t.username) + '）</span></span></button>';
            }).join('') : '<div class="empty">没有匹配的教师账号，请先在「教师管理」里新建账号</div>';
          } catch (e) {
            teacherList.innerHTML = '<div class="empty">' + esc(e.message) + '</div>';
          }
        }

        $('[data-teacher-toggle]', root).onclick = function () {
          teacherPanel.hidden = !teacherPanel.hidden;
          if (!teacherPanel.hidden) {
            teacherKeyword.value = '';
            loadTeachers();
          }
        };
        $('[data-teacher-search]', root).onclick = loadTeachers;
        teacherKeyword.onkeydown = function (e) { if (e.key === 'Enter') loadTeachers(); };
        teacherList.onclick = function (e) {
          var btn = e.target.closest('[data-teacher-pick]');
          if (!btn) return;
          teacherInput.value = btn.getAttribute('data-teacher-pick');
          teacherPanel.hidden = true;
        };
      });
    }

    async function showTeamDetail(team) {
      try {
        var detail = await request('/api/team/' + team.id);
        var memberHtml = '<div class="loading" id="team-members">加载成员...</div>';
        openModal('社团详情：' + team.name,
          '<div class="kv"><span class="k">ID</span><span class="v">' + esc(detail.id) + '</span>' +
          '<span class="k">分类</span><span class="v">' + esc(categoryLabel(detail.categoryId)) + '</span>' +
          '<span class="k">学生社长</span><span class="v">' + esc(detail.studentLeader || '无') + '</span>' +
          '<span class="k">指导老师</span><span class="v">' + esc(detail.advisor || detail.leader || '无') + '</span>' +
          '<span class="k">地点</span><span class="v">' + esc(detail.location || '-') + '</span>' +
          '<span class="k">创建时间</span><span class="v">' + esc(fmt(detail.createTime)) + '</span>' +
          '<span class="k">介绍</span><span class="v">' + esc(detail.details || '-') + '</span></div>' +
          '<div class="member-head"><h3 id="member-count">成员管理</h3>' +
          (isAdmin() ? '<button class="small" id="member-refresh">刷新</button>' +
            '<button class="small primary" id="member-add">添加成员</button>' : '') + '</div>' +
          '<div class="hint inline role-legend">角色：' +
            '<span class="badge role-member">成员</span>普通社员 ' +
            '<span class="badge role-president">社长</span>负责本社团审批与考勤 ' +
            '<span class="badge role-teacher">老师</span>指导教师，同样可管理本社团' + '</div>' +
          memberHtml,
          function () { return true; }, '关闭');
        var detailModal = $('.modal', $('#modal-root'));
        if (detailModal) detailModal.classList.add('team-detail');

        async function loadMembers() {
          var rows = await request('/api/team/' + team.id + '/member-rows');
          var countLabel = $('#member-count');
          if (countLabel) countLabel.textContent = '成员管理（' + rows.length + ' 人）';
          var box = $('#team-members');
          if (!box) return;
          // 空列表时 pageTable 返回的是 .empty 而不是 .table-wrap，
          // 不能直接 replace 掉外层——否则 #team-members 会被连同删掉，
          // 之后再加成员就永远刷新不出来（v1.8「加了人不显示」的根因）
          box.outerHTML = '<div id="team-members">' + pageTable(['姓名', '账号', '班级', '角色', '手机号', '加入时间', '操作'], rows, function (m) {
            var acts = '';
            if (isAdmin()) {
              acts = '<button class="small" data-mact="role" data-mid="' + m.memberId + '" data-role="' +
                (m.role == null ? 0 : m.role) + '">改角色</button>' +
                '<button class="small danger" data-mact="remove" data-mid="' + m.memberId + '">移除</button>';
            }
            return '<tr><td class="cell-nowrap">' + esc(m.userName || '-') + '</td><td class="cell-nowrap">' +
              esc(m.account || '-') + '</td><td class="cell-nowrap">' + esc(m.className || '-') + '</td><td>' +
              roleBadge(m.role) + '</td><td class="cell-nowrap">' + esc(m.phone || '-') + '</td><td class="cell-nowrap">' +
              esc(m.joinTime || '-') + '</td><td class="actions">' + acts + '</td></tr>';
          }, '暂无成员：点右上角「添加成员」，按班级或姓名从花名册里选人') + '</div>';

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
              // v1.10.2：以前这里用 m.role，但 m 只存在于 pageTable 的 map 回调里，
              // 事件绑定时作用域内没有 m → 点击直接抛 ReferenceError，表现为「改角色点了没反应」。
              // 改成从按钮的 data-role 读当前角色。
              var currentRole = btn.getAttribute('data-role');
              openFormModal('调整成员角色', [
                { name: 'role', label: '角色', type: 'select', options: [
                  { value: '0', label: '成员' },
                  { value: '2', label: '社长' }, { value: '3', label: '老师' }
                ] }
              ], { role: String(currentRole == null ? 0 : currentRole) }, async function (payload) {
                await request('/api/team/' + team.id + '/member/' + mid, { method: 'PUT', body: payload });
                toast('已保存');
                setTimeout(loadMembers, 300);
              });
            };
          });
        }

        await loadMembers();

        var refreshBtn = $('#member-refresh');
        if (refreshBtn) refreshBtn.onclick = function () { loadMembers(); };

        var addBtn = $('#member-add');
        if (addBtn) {
          addBtn.onclick = async function () {
            var classes = [];
            var classError = '';
            try {
              var clsData = await request('/api/roster/class-list');
              classes = ((clsData && clsData.classes) || []).map(function (c) { return c.name; });
            } catch (e) {
              classError = e.message || '班级列表加载失败';
            }

            openModal('批量添加成员',
              (classError ? '<div class="hint warn">' + esc(classError) + '，可直接输入班级名称。</div>' : '') +
              '<div class="batch-add-panel">' +
                '<label class="field"><span>按班级筛选</span>' +
                  '<input id="add-class" maxlength="100" list="add-class-list" placeholder="选择班级，或直接输入（如 24化工工艺2班）" autocomplete="off">' +
                  '<datalist id="add-class-list">' +
                    classes.map(function (c) { return '<option value="' + esc(c) + '"></option>'; }).join('') +
                  '</datalist></label>' +
                '<label class="field"><span>按姓名 / 手机号搜索</span>' +
                  '<div class="row-inline"><input id="add-keyword" maxlength="100" placeholder="输入学生姓名或手机号">' +
                  '<button id="add-search">搜索</button></div></label>' +
                '<div id="add-candidates" class="hint">选择班级或输入关键字后点击搜索</div>' +
                '<div class="batch-add-toolbar">' +
                  '<button class="small" id="add-select-all">全选</button>' +
                  '<button class="small" id="add-clear">清空</button>' +
                  '<span class="spacer"></span>' +
                  '<span class="hint inline" id="add-count">已选 0 人</span>' +
                '</div>' +
                '<label class="field"><span>角色</span><select id="member-role">' +
                  '<option value="0">成员</option>' +
                  '<option value="2">社长</option></select></label>' +
              '</div>',
              async function () {
                var checked = document.querySelectorAll('#add-candidates input[type=checkbox]:checked:not([disabled])');
                if (!checked.length) { toast('请先选择学生', 'err'); return false; }
                // v1.10 修复：勾选框把花名册ID放在 data-roster 上，原来读 box.value
                // 拿到空字符串 → 提交 rosterIds=[0] → 后端全部判为「ID不合法」，
                // 于是出现「提示已加入、成员列表却始终为空」。
                var ids = Array.prototype.map.call(checked, function (box) {
                  return Number(box.getAttribute('data-roster'));
                }).filter(function (id) { return id > 0; });
                if (!ids.length) { toast('没有读到有效的学生ID，请重新搜索后再试', 'err'); return false; }
                var data = await request('/api/team/' + team.id + '/members/batch-add', {
                  method: 'POST',
                  body: { rosterIds: ids, role: $('#member-role').value }
                });
                if (data.added > 0) {
                  toast('已加入 ' + data.added + ' 名成员' +
                    (data.skipped ? '，跳过 ' + data.skipped + ' 名（已在社团中或数据有误）' : '') +
                    '，当前共 ' + (data.totalMembers || '-') + ' 人');
                } else {
                  var reason = (data.skippedDetail || []).slice(0, 3).map(function (s) { return s.reason; }).join('；');
                  toast('没有加入任何成员：' + (reason || '请检查学生数据'), 'err');
                }
                // 关掉添加弹窗后立刻重开详情，让成员列表当场刷新，
                // 避免“加完看不到人、以为没成功”
                setTimeout(function () { showTeamDetail(team); }, 200);
                return false;
              }, '批量加入');

            var candidatesBox = $('#add-candidates');

            function syncCount() {
              var checked = document.querySelectorAll('#add-candidates input[type=checkbox]:checked:not([disabled])');
              var counter = $('#add-count');
              if (counter) counter.textContent = '已选 ' + checked.length + ' 人';
            }

            async function searchCandidates() {
              var className = ($('#add-class').value || '').trim();
              var keyword = ($('#add-keyword').value || '').trim();
              // v1.10：不再要求先输关键字，打开弹窗就列出可添加的学生（最新 300 人）
              candidatesBox.innerHTML = '<div class="loading">加载花名册...</div>';
              try {
                var data = await request('/api/team/' + team.id + '/member-candidates', {
                  query: { className: className || undefined, keyword: keyword || undefined, limit: 300 }
                });
                var rows = (data && data.rows) || [];
                if (!rows.length) {
                  candidatesBox.innerHTML = '<div class="empty">没有匹配的学生，' +
                    '请确认班级名称是否完整（可在「学生花名册」里查看班级全称）</div>';
                  syncCount();
                  return;
                }
                candidatesBox.innerHTML = '<div class="batch-add-list">' + rows.map(function (r) {
                  return '<label class="batch-add-row' + (r.inTeam ? ' disabled' : '') + '">' +
                    '<input type="checkbox" data-roster="' + r.rosterId + '"' + (r.inTeam ? ' disabled' : '') + '>' +
                    '<span class="name">' + esc(r.realName) + '</span>' +
                    '<span class="cls">' + esc(r.className || '-') + '</span>' +
                    '<span class="cls">' + esc(r.phone || '') + '</span>' +
                    (r.inTeam ? '<span class="tag-in">已加入</span>' : '') +
                    '</label>';
                }).join('') + '</div>' +
                  '<div class="hint">共 ' + rows.length + ' 人，已加入本社团的会置灰、不可重复勾选。</div>';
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
            $('#add-class').onkeydown = function (e) { if (e.key === 'Enter') searchCandidates(); };
            $('#add-keyword').onkeydown = function (e) { if (e.key === 'Enter') searchCandidates(); };
            $('#add-select-all').onclick = function () {
              $$('#add-candidates input[type=checkbox]:not([disabled])').forEach(function (box) { box.checked = true; });
              syncCount();
            };
            $('#add-clear').onclick = function () {
              $$('#add-candidates input[type=checkbox]').forEach(function (box) { box.checked = false; });
              syncCount();
            };
            // 打开弹窗就列出花名册，避免「以为加了其实没选到人」
            searchCandidates();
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
                  // 关闭高危确认弹窗及其外层的归档列表弹窗
                  closeAllModals();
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
          '<label class="field"><span>社团名称（每行一个）</span><textarea id="batch-names" maxlength="10000" placeholder="篮球社&#10;摄影社"></textarea></label>',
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

  /* ---------------- Markdown 正文编辑器（v1.10 独立子页面） ---------------- */

  /**
   * Markdown → 安全 HTML
   *
   * <p>用内置的 marked 解析、DOMPurify 净化（不依赖外网 CDN，离线也能用）。
   * breaks: true 是为了兼容历史纯文本正文——老内容里的换行仍然会显示成换行。
   */
  function renderMarkdown(text) {
    var source = text === null || text === undefined ? '' : String(text);
    if (!window.marked || !window.DOMPurify) {
      return '<div style="white-space:pre-wrap">' + esc(source) + '</div>';
    }
    try {
      var html = window.marked.parse(source, { gfm: true, breaks: true });
      return window.DOMPurify.sanitize(html, { ADD_ATTR: ['target'] });
    } catch (e) {
      return '<div style="white-space:pre-wrap">' + esc(source) + '</div>';
    }
  }

  /** 编辑器骨架：工具栏 + 输入区 + 实时预览 + 字数统计 */
  function markdownEditorHtml(initialValue) {
    var toolbar = [
      ['bold', 'B', '粗体（Ctrl+B）', 'b'],
      ['italic', 'I', '斜体（Ctrl+I）', 'i'],
      ['h2', 'H2', '二级标题', ''],
      ['h3', 'H3', '三级标题', ''],
      ['ul', '• 列表', '无序列表', ''],
      ['ol', '1. 列表', '有序列表', ''],
      ['quote', '引用', '引用段落', ''],
      ['code', '代码', '代码块', ''],
      ['table', '表格', '插入表格', ''],
      ['link', '链接', '插入链接', ''],
      ['image', '图片', '插入图片', '']
    ].map(function (item) {
      return '<button type="button" data-md-cmd="' + item[0] + '" title="' + esc(item[2]) + '">' + item[1] + '</button>';
    }).join('');

    return '<div class="md-editor mode-split">' +
      '<div class="md-toolbar">' + toolbar + '<span class="spacer"></span>' +
        '<button type="button" class="small" data-md-mode="edit">编辑</button>' +
        '<button type="button" class="small active" data-md-mode="split">分栏</button>' +
        '<button type="button" class="small" data-md-mode="preview">预览</button>' +
      '</div>' +
      '<div class="md-body">' +
        '<textarea class="md-input" maxlength="20000" spellcheck="false" placeholder="在这里写正文，支持 Markdown：&#10;**加粗**、*斜体*、## 标题、- 列表、> 引用、| 表格 |&#10;也可以直接把截图粘贴到这里自动上传">' +
        esc(initialValue || '') + '</textarea>' +
        '<div class="md-preview markdown-body"></div>' +
      '</div>' +
      '<div class="md-foot"><span class="md-count">0 字</span><span class="spacer"></span>' +
        '<span class="hint">正文存 Markdown 原文，手机端同样按 Markdown 渲染</span></div>' +
      '<input class="md-file" type="file" accept="image/*" multiple hidden>' +
      '</div>';
  }

  /** 绑定编辑器交互 */
  function bindMarkdownEditor(root) {
    if (!root) return;
    var textarea = $('.md-input', root);
    var preview = $('.md-preview', root);
    var counter = $('.md-count', root);
    var fileInput = $('.md-file', root);
    if (!textarea || !preview) return;

    function refresh() {
      preview.innerHTML = renderMarkdown(textarea.value);
      if (counter) counter.textContent = textarea.value.length + ' 字';
    }

    function surround(before, after, placeholder) {
      var start = textarea.selectionStart;
      var end = textarea.selectionEnd;
      var value = textarea.value;
      var selected = value.slice(start, end) || placeholder || '文本';
      textarea.value = value.slice(0, start) + before + selected + after + value.slice(end);
      textarea.selectionStart = start + before.length;
      textarea.selectionEnd = start + before.length + selected.length;
      textarea.focus();
      refresh();
    }

    function prefixLines(prefix) {
      var start = textarea.selectionStart;
      var end = textarea.selectionEnd;
      var value = textarea.value;
      var lineStart = value.lastIndexOf('\n', start - 1) + 1;
      var lineEnd = value.indexOf('\n', end);
      if (lineEnd < 0) lineEnd = value.length;
      var block = value.slice(lineStart, lineEnd) || '内容';
      var next = block.split('\n').map(function (line, i) {
        return prefix.replace('{n}', i + 1) + line;
      }).join('\n');
      textarea.value = value.slice(0, lineStart) + next + value.slice(lineEnd);
      textarea.selectionStart = lineStart;
      textarea.selectionEnd = lineStart + next.length;
      textarea.focus();
      refresh();
    }

    function insertText(text) {
      var start = textarea.selectionStart;
      var value = textarea.value;
      textarea.value = value.slice(0, start) + text + value.slice(textarea.selectionEnd);
      textarea.selectionStart = textarea.selectionEnd = start + text.length;
      textarea.focus();
      refresh();
    }

    function uploadImage(file) {
      if (!file) return;
      var form = new FormData();
      form.append('file', file);
      request('/api/upload/uploadImage', { method: 'POST', body: form })
        .then(function (url) {
          var name = (file.name || '图片').replace(/\.[^.]+$/, '');
          insertText('![' + name + '](' + url + ')');
          toast('图片已插入');
        })
        .catch(function (e) { toast(e.message || '图片上传失败', 'err'); });
    }

    root.addEventListener('click', function (e) {
      var cmdBtn = e.target.closest('[data-md-cmd]');
      if (cmdBtn) {
        e.preventDefault();
        var cmd = cmdBtn.getAttribute('data-md-cmd');
        if (cmd === 'bold') surround('**', '**', '加粗文字');
        else if (cmd === 'italic') surround('*', '*', '斜体文字');
        else if (cmd === 'h2') prefixLines('## ');
        else if (cmd === 'h3') prefixLines('### ');
        else if (cmd === 'ul') prefixLines('- ');
        else if (cmd === 'ol') prefixLines('{n}. ');
        else if (cmd === 'quote') prefixLines('> ');
        else if (cmd === 'code') surround('\n```\n', '\n```\n', '代码');
        else if (cmd === 'table') insertText('\n| 项目 | 内容 |\n| --- | --- |\n| 示例 | 示例 |\n');
        else if (cmd === 'link') surround('[', '](https://)', '链接文字');
        else if (cmd === 'image') {
          if (fileInput) fileInput.click();
        }
        return;
      }
      var modeBtn = e.target.closest('[data-md-mode]');
      if (modeBtn) {
        e.preventDefault();
        var mode = modeBtn.getAttribute('data-md-mode');
        root.className = 'md-editor mode-' + mode;
        $$('[data-md-mode]', root).forEach(function (b) {
          b.classList.toggle('active', b.getAttribute('data-md-mode') === mode);
        });
        if (mode !== 'edit') refresh();
      }
    });

    textarea.addEventListener('input', refresh);
    textarea.addEventListener('keydown', function (e) {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'b') {
        e.preventDefault();
        surround('**', '**', '加粗文字');
      } else if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'i') {
        e.preventDefault();
        surround('*', '*', '斜体文字');
      }
    });
    textarea.addEventListener('paste', function (e) {
      var items = (e.clipboardData && e.clipboardData.items) || [];
      for (var i = 0; i < items.length; i++) {
        if (items[i].type && items[i].type.indexOf('image/') === 0) {
          var file = items[i].getAsFile();
          if (file) {
            e.preventDefault();
            uploadImage(file);
            return;
          }
        }
      }
    });
    if (fileInput) {
      fileInput.addEventListener('change', function () {
        Array.prototype.slice.call(fileInput.files || []).forEach(uploadImage);
        fileInput.value = '';
      });
    }
    refresh();
  }

  /**
   * 打开发布 / 编辑页面（v1.10）
   *
   * <p>原来正文编辑器塞在弹窗里，双栏后每栏只有 300px 宽，几千字的活动推文根本没法看。
   * 改成独立的 hash 子页面（#/news-editor），编辑器占满整屏，返回列表时状态保留。
   *
   * @param {object|null} row 新闻行，null 表示新建
   */
  function openNewsEditor(row) {
    state.newsEditor = { id: row ? row.id : null };
    location.hash = '#/news-editor';
  }

  function newsDraftKey(id) { return NEWS_DRAFT_KEY + (id ? 'edit-' + id : 'new'); }
  function readNewsDraft(key) {
    try { return readJson(sessionStorage.getItem(key), null); } catch (e) { return null; }
  }
  function writeNewsDraft(key, draft) {
    try { sessionStorage.setItem(key, JSON.stringify(draft)); } catch (e) { /* 隐私模式忽略 */ }
  }
  function clearNewsDraft(key) {
    try { sessionStorage.removeItem(key); } catch (e) { /* 忽略 */ }
  }

  async function pageNewsEditor(main) {
    var id = state.newsEditor ? state.newsEditor.id : null;
    var draftKey = newsDraftKey(id);
    var n = {};
    if (id) {
      try {
        n = await request('/api/news/detail/' + id);
      } catch (e) {
        main.innerHTML = '<div class="card"><h3>内容加载失败</h3><div class="hint">' + esc(e.message) +
          '</div><div class="hint"><button id="ne-back">返回列表</button></div></div>';
        var backErr = $('#ne-back');
        if (backErr) backErr.onclick = function () { location.hash = '#/news'; };
        return;
      }
    }

    var draft = readNewsDraft(draftKey);
    if (draft) {
      Object.keys(draft).forEach(function (k) {
        if (k !== 'savedAt') n[k] = draft[k];
      });
    }

    var teams = [];
    try { teams = await getTeams(); } catch (e) { /* 忽略 */ }

    main.innerHTML =
      '<div class="news-editor-page">' +
        head(id ? '编辑内容' : '发布内容', '正文在独立页面编辑，空间更大；支持 Markdown，可直接粘贴截图上传',
          '<button id="ne-back">返回列表</button>') +
        '<div class="card">' +
          '<div class="grid cols-2" style="gap:0 16px">' +
            '<label class="field"><span>标题 *</span><input id="ne-title" maxlength="200" value="' + esc(n.title || '') + '"></label>' +
            '<label class="field"><span>类型</span><select id="ne-type">' +
              [['0', '活动'], ['1', '新闻'], ['2', '公告']].map(function (o) {
                return '<option value="' + o[0] + '"' +
                  (String(n.type === undefined ? '1' : n.type) === o[0] ? ' selected' : '') + '>' + o[1] + '</option>';
              }).join('') + '</select></label>' +
            '<label class="field"><span>所属社团</span><select id="ne-team">' +
              '<option value="">平台（不限社团）</option>' +
              (teams || []).map(function (t) {
                return '<option value="' + esc(t.id) + '"' +
                  (String(n.teamId || '') === String(t.id) ? ' selected' : '') + '>' + esc(t.name) + '</option>';
              }).join('') + '</select></label>' +
            '<label class="field"><span>封面地址（可留空）</span><input id="ne-image" maxlength="500" value="' + esc(n.image || '') +
              '" placeholder="/images/xxx.png"></label>' +
            '<label class="field"><span>是否置顶</span><select id="ne-top">' +
              '<option value="0"' + (String(n.hasTop || '0') === '0' ? ' selected' : '') + '>否</option>' +
              '<option value="1"' + (String(n.hasTop || '0') === '1' ? ' selected' : '') + '>是</option></select></label>' +
            '<label class="field"><span>状态</span><select id="ne-status">' +
              '<option value="1"' + (Number(n.status === undefined ? 1 : n.status) === 1 ? ' selected' : '') + '>已发布</option>' +
              '<option value="0"' + (Number(n.status) === 0 ? ' selected' : '') + '>草稿</option></select></label>' +
            '<label class="field"><span>活动名额（0 表示不限）</span><input id="ne-max" type="number" min="0" max="999999" value="' +
              esc(n.maxParticipants || 0) + '"></label>' +
          '</div>' +
          '<div class="field-label"><span>正文</span>' +
            '<span class="hint" style="margin:0">支持 Markdown（## 标题、**加粗**、- 列表、| 表格 |），可直接粘贴截图</span></div>' +
          '<div class="editor-wrap">' + markdownEditorHtml(n.details || '') + '</div>' +
          '<div class="editor-actions">' +
            '<span class="hint" id="ne-tip">' +
              (draft ? '已恢复未保存草稿 <button type="button" class="small" id="ne-drop-draft">放弃草稿</button>' : '') +
            '</span><span class="spacer"></span>' +
            '<button id="ne-cancel">取消</button>' +
            '<button class="primary" id="ne-save">' + (id ? '保存修改' : '发布') + '</button>' +
          '</div>' +
        '</div>' +
      '</div>';

    var editor = $('.md-editor');
    if (editor) editor.classList.add('large');
    bindMarkdownEditor(editor);

    // 切页自动保存草稿到 sessionStorage（按新建/编辑目标分别存储，返回后自动恢复）
    function saveDraft() {
      writeNewsDraft(draftKey, {
        title: $('#ne-title').value,
        type: $('#ne-type').value,
        teamId: $('#ne-team').value,
        image: $('#ne-image').value,
        hasTop: $('#ne-top').value,
        status: $('#ne-status').value,
        maxParticipants: $('#ne-max').value,
        details: $('.md-input').value,
        savedAt: Date.now()
      });
    }
    ['#ne-title', '#ne-type', '#ne-team', '#ne-image', '#ne-top', '#ne-status', '#ne-max', '.md-input']
      .forEach(function (sel) {
        var el = $(sel);
        if (el) {
          el.addEventListener('input', saveDraft);
          el.addEventListener('change', saveDraft);
        }
      });
    var dropDraft = $('#ne-drop-draft');
    if (dropDraft) dropDraft.onclick = function () {
      clearNewsDraft(draftKey);
      toast('已放弃草稿');
      renderMain('news-editor');
    };

    $('#ne-back').onclick = function () { location.hash = '#/news'; };
    $('#ne-cancel').onclick = function () { location.hash = '#/news'; };

    $('#ne-save').onclick = function () {
      var btn = this;
      var title = ($('#ne-title').value || '').trim();
      if (!title) { toast('请填写标题', 'err'); return; }
      var teamValue = $('#ne-team').value;
      var payload = {
        title: title,
        type: Number($('#ne-type').value),
        teamId: teamValue ? Number(teamValue) : null,
        image: ($('#ne-image').value || '').trim(),
        hasTop: $('#ne-top').value,
        status: Number($('#ne-status').value),
        maxParticipants: Number($('#ne-max').value) || 0,
        details: $('.md-input').value
      };
      if (id) payload.id = id;
      btn.textContent = '保存中…';
      withBusy(btn, async function () {
        try {
          await request('/api/news', { method: id ? 'PUT' : 'POST', body: payload });
          clearNewsDraft(draftKey);
          toast(id ? '已保存' : '已发布');
          state.teams = null;
          location.hash = '#/news';
        } catch (e) {
          toast(e.message, 'err');
          btn.textContent = id ? '保存修改' : '发布';
        }
      });
    };
  }

  /* ---------------- 新闻活动 ---------------- */

  async function pageNews(main) {
    main.innerHTML = head('新闻活动', '活动、新闻与公告的统一管理',
      isAdmin() ? '<button class="primary" id="news-add">发布内容</button>' : '') +
      '<div class="card"><div class="toolbar">' +
        '<label class="field"><span>关键字</span><input id="news-title" maxlength="100" placeholder="标题 / 正文"></label>' +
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
            if (act === 'edit') openNewsEditor(row);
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
          (n.details && String(n.details).trim()
            ? '<div class="markdown-body">' + renderMarkdown(n.details) + '</div>'
            : '<div class="hint">暂无正文</div>'),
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


    $('#news-search').onclick = load;
    if (isAdmin()) $('#news-add').onclick = function () { openNewsEditor(null); };
    load();
  }

  /* ---------------- 学生花名册 ---------------- */

  async function pageRoster(main) {
    main.innerHTML = head('学生花名册', '真实数据库 · 按年级与班级名单管理，支持新增、编辑、删除、启停、导入导出',
      '<button id="roster-class-list">班级名单</button>' +
      '<button id="roster-export">导出 CSV</button>' +
      '<button id="roster-template">下载模板</button>' +
      '<button class="primary" id="roster-add">补录学生</button>') +
      '<div class="card"><div class="toolbar toolbar-wrap">' +
        '<label class="field"><span>年级</span><select id="roster-semester"><option value="">全部年级</option></select></label>' +
        '<label class="field"><span>班级</span><select id="roster-class"><option value="">全部班级</option></select></label>' +
        '<label class="field"><span>社团</span><select id="roster-team"><option value="">全部社团</option></select></label>' +
        '<label class="field"><span>关键字</span><input id="roster-name" maxlength="100" placeholder="姓名 / 班级 / 学号 / 手机号"></label>' +
        '<label class="field"><span>状态</span><select id="roster-status"><option value="">全部</option>' +
        '<option value="1">启用</option><option value="0">停用</option></select></label>' +
        '<button id="roster-search">查询</button>' +
        '<span class="spacer"></span>' +
        '<label class="field" style="min-width:190px"><span>Excel / CSV 导入</span><input id="roster-file" type="file" accept=".xlsx,.xls,.csv,.txt"></label>' +
        '<label class="field"><span>导入方式' + helpTip('决定同名学生怎么处理；不确定时选「增量追加」，先看预览再确认') +
          '</span><select id="roster-mode">' +
        '<option value="append">增量追加</option><option value="update">按学号更新</option>' +
        '<option value="replace">按学期重建</option></select></label>' +
        '<button id="roster-import" title="先解析预览，确认后才真正写入数据库">导入</button>' +
      '</div><div class="hint" id="roster-mode-help">增量追加：只新增没见过的学生；已有学生跳过并在预览里提示，不会覆盖原资料。</div>' +
      '<div class="hint">导入支持 .xlsx / .xls / .csv：列顺序不限，会自动识别姓名、班级、学号、手机号、身份证、性别；' +
        '有身份证时按证件号自动识别男女（第 17 位奇男偶女），优先于表格手填的性别。' +
        '「每列一个班」的横排名单也能读，合并单元格会自动补全。导入前先预览，确认后才写库。</div>' +
      '<div id="roster-summary" class="hint inline"></div>' +
      '<div id="roster-table"><div class="loading">加载中...</div></div></div>';

    var currentPage = 1;

    async function loadSemesters() {
      try {
        var data = await request('/api/roster/grades');
        var list = (data && data.grades) || [];
        $('#roster-semester').innerHTML = '<option value="">全部年级</option>' + list.map(function (g) {
          return '<option value="' + esc(g.grade) + '">' + esc(g.grade) +
            '（' + esc(g.classCount) + ' 个班 · ' + esc(g.studentCount) + ' 人）</option>';
        }).join('');
        // v1.10.1：默认「全部年级」，不再默认选中最新年级。
        // 之前默认落在 26级，管理员搜 24级 的学生 → 被年级条件过滤掉、
        // 页面显示「暂无花名册数据」，看起来像"导入失败/人丢了"。
        $('#roster-semester').value = '';
      } catch (e) { /* 忽略 */ }
    }

    async function loadClasses() {
      try {
        var semester = $('#roster-semester').value;
        var data = await request('/api/roster/class-list', { query: { grade: semester } });
        var list = ((data && data.classes) || []).map(function (c) { return c.name; });
        $('#roster-class').innerHTML = '<option value="">全部班级</option>' + list.map(function (c) {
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
          ['ID', '年级', '班级', '学号', '姓名', '性别', '手机号', '所属社团', '身份证', '状态', '操作'], rows, function (r) {
            return '<tr><td>' + esc(r.id) + '</td><td>' + esc(r.semester) + '</td><td><a href="javascript:void(0)" data-act="detail" data-id="' + r.id + '">' +
              esc(r.className) + '</a></td><td>' + esc(r.studentNo || '-') + '</td><td>' + esc(r.realName) + '</td><td>' + esc(r.gender || '-') +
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
            withBusy(btn, async function () {
              try {
                await request('/api/roster/student/' + id + '/' + act, { method: 'PUT' });
                toast('操作成功');
                load();
              } catch (e) { toast(e.message, 'err'); }
            });
          };
        });
      } catch (e) { $('#roster-table').innerHTML = '<div class="empty">' + esc(e.message) + '</div>'; }
    }

    function memberRoleLabel(role) {
      var code = Number(role);
      if (code === 2) return '社长';
      if (code === 3) return '老师';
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

        var roleById = {};
        list.forEach(function (m) { roleById[String(m.memberId)] = Number(m.role) || 0; });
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
                { value: '0', label: '成员' },
                { value: '2', label: '社长' }
              ] }
            ], { role: String(roleById[memberId] || 0) }, async function (payload) {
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
          '<span class="k">学号</span><span class="v">' + esc(r.studentNo || '未录入') + '</span>' +
          '<span class="k">姓名</span><span class="v">' + esc(r.realName) + '</span>' +
          '<span class="k">性别</span><span class="v">' + esc(r.gender || '-') + '</span>' +
          '<span class="k">手机号</span><span class="v">' + esc(r.phone || '未录入') + '</span>' +
          '<span class="k">身份证</span><span class="v">' + (r.hasIdCard
            ? esc(r.idCardMask || '已录入（仅存哈希）') : '未录入') + '</span>' +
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
                { value: '0', label: '成员' },
                { value: '2', label: '社长' }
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

    /**
     * 补录 / 编辑学生（v1.10）：年级与班级都是下拉，班级来自班级名单，
     * 不再让管理员手输班级（同一班级多种写法会让考勤和报表统计口径分裂）。
     */
    async function openRosterForm(row, done) {
      var grades = [];
      try {
        // v1.10.2：补录按「班级名单」的年级，避免花名册清空后没有年级可选
        grades = ((await request('/api/roster/grades', { query: { source: 'class' } })).grades) || [];
      } catch (e) { /* 忽略 */ }

      var gradeValues = grades.map(function (g) { return g.grade; });
      if (row && row.semester && gradeValues.indexOf(row.semester) < 0) {
        gradeValues.unshift(row.semester);
      }
      if (!gradeValues.length && row) gradeValues = [row.semester || ''];
      var initialGrade = row ? (row.semester || '') : (($('#roster-semester').value) || gradeValues[0] || '');

      // 年级选项单独拼好再插进模板：直接写 A + map().join('') || '兜底' 会因为
      // 运算符优先级（+ 高于 ||）把后面的班级/姓名等所有字段一起吞掉，弹窗只剩一个年级下拉。
      var gradeOptions = gradeValues.map(function (g) {
        return '<option value="' + esc(g) + '"' + (g === initialGrade ? ' selected' : '') + '>' +
          esc(g) + '</option>';
      }).join('');
      if (!gradeOptions) {
        gradeOptions = '<option value="">请先在「班级名单」中新增年级</option>';
      }

      var body =
        '<form id="roster-form">' +
        '<div class="grid cols-2" style="gap:0 16px">' +
          '<label class="field"><span>年级 *</span><select id="rf-grade">' + gradeOptions +
          '</select></label>' +
          '<label class="field"><span>班级 *</span><select id="rf-class"><option value="">加载中...</option></select></label>' +
          '<label class="field"><span>姓名 *</span><input id="rf-name" maxlength="50" value="' + esc(row ? row.realName || '' : '') + '"></label>' +
          '<label class="field"><span>学号（可留空）</span><input id="rf-no" maxlength="50" value="' + esc(row ? row.studentNo || '' : '') +
            '" placeholder="各类名单里最可靠的识别依据"></label>' +
          '<label class="field"><span>性别</span><select id="rf-gender">' +
            [['', '未填'], ['男', '男'], ['女', '女']].map(function (o) {
              return '<option value="' + o[0] + '"' + (String(row ? row.gender || '' : '') === o[0] ? ' selected' : '') +
                '>' + o[1] + '</option>';
            }).join('') + '</select></label>' +
          '<label class="field"><span>手机号（可留空）</span><input id="rf-phone" maxlength="20" value="' +
            esc(row ? row.phone || '' : '') + '"></label>' +
          '<label class="field"><span>' + (row ? '身份证号（留空表示不修改）' : '身份证号（可留空）') +
            '</span><input id="rf-idcard" maxlength="18" placeholder="18 位身份证号，只保存加密哈希"></label>' +
          '<label class="field"><span>状态</span><select id="rf-status">' +
            '<option value="1"' + (!row || Number(row.status) === 1 ? ' selected' : '') + '>启用</option>' +
            '<option value="0"' + (row && Number(row.status) === 0 ? ' selected' : '') + '>停用</option>' +
          '</select></label>' +
        '</div>' +
        '<div class="hint" id="rf-class-hint">班级只能在「班级名单」里维护，若下拉为空请先在班级名单中导入。</div>' +
        '</form>';

      openModal(row ? '编辑学生' : '补录学生', body, async function () {
        var grade = $('#rf-grade').value;
        var className = $('#rf-class').value;
        var realName = ($('#rf-name').value || '').trim();
        if (!grade) { toast('请先选择年级', 'err'); return false; }
        if (!className) { toast('请选择班级；若下拉为空，请先在「班级名单」中导入该年级班级', 'err'); return false; }
        if (!realName) { toast('请填写姓名', 'err'); return false; }
        var payload = {
          semester: grade,
          className: className,
          realName: realName,
          studentNo: ($('#rf-no').value || '').trim(),
          gender: $('#rf-gender').value,
          phone: ($('#rf-phone').value || '').trim(),
          idCard: ($('#rf-idcard').value || '').trim(),
          status: Number($('#rf-status').value)
        };
        if (row) {
          await request('/api/roster/student/' + row.id, { method: 'PUT', body: payload });
          toast('已保存');
        } else {
          await request('/api/roster/student', { method: 'POST', body: payload });
          toast('补录成功');
        }
        done();
        return true;
      }, row ? '保存' : '补录');

      async function loadClasses(grade, selected) {
        var select = $('#rf-class');
        if (!select) return;
        if (!grade) {
          select.innerHTML = '<option value="">请先选择年级</option>';
          return;
        }
        select.innerHTML = '<option value="">加载中...</option>';
        try {
          var data = await request('/api/roster/class-list', { query: { grade: grade } });
          var list = (data && data.classes) || [];
          if (!list.length) {
            select.innerHTML = '<option value="">该年级还没有班级名单</option>';
            var hintBox = $('#rf-class-hint');
            if (hintBox) hintBox.innerHTML = '「' + esc(grade) + '」还没有班级名单：请关闭本窗口，点右上角「班级名单」导入或新增班级。';
            return;
          }
          select.innerHTML = list.map(function (c) {
            return '<option value="' + esc(c.name) + '"' +
              (selected && selected === c.name ? ' selected' : '') + '>' + esc(c.name) +
              (c.studentCount ? '（' + c.studentCount + ' 人）' : '') + '</option>';
          }).join('');
          if (!selected && list.length === 1) select.value = list[0].name;
        } catch (e) {
          select.innerHTML = '<option value="">班级加载失败</option>';
        }
      }

      var gradeSelect = $('#rf-grade');
      if (gradeSelect) {
        gradeSelect.onchange = function () { loadClasses(gradeSelect.value, ''); };
      }
      loadClasses(initialGrade, row ? row.className : '');
    }

    var MODE_HELP = {
      append: '增量追加：只新增没见过的学生；已有学生跳过并在预览里提示，不会覆盖原资料。',
      update: '按学号更新：学号能对上的学生覆盖其班级/姓名/手机号等信息，对不上的新增；适合每学期换一份新名单。',
      replace: '按学期重建：把该年级现有花名册全部清空后按这份表重建，学生账号与社团成员会级联清除，操作前请先备份。'
    };
    $('#roster-mode').onchange = function () { $('#roster-mode-help').textContent = MODE_HELP[this.value] || ''; };
    $('#roster-search').onclick = function () { currentPage = 1; load(); };
    $('#roster-name').onkeydown = function (e) { if (e.key === 'Enter') { currentPage = 1; load(); } };
    $('#roster-semester').onchange = function () { currentPage = 1; loadClasses(); load(); };
    $('#roster-class').onchange = function () { currentPage = 1; load(); };
    $('#roster-status').onchange = function () { currentPage = 1; load(); };
    $('#roster-team').onchange = function () { currentPage = 1; load(); };

    $('#roster-add').onclick = function () { openRosterForm(null, load); };
    var classListBtn = $('#roster-class-list');
    if (classListBtn) classListBtn.onclick = function () { showClassList(); };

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
          setTimeout(function () { URL.revokeObjectURL(a.href); }, 60000);
        })
        .catch(function (e) { toast(e.message, 'err'); });
    };

    // v1.10 修复：原来用 window.open 直接打开接口地址，浏览器不会带 token 头
    // → 后端鉴权失败返回「未登录」。改为 fetch 带 token 拿 blob 再触发下载。
    $('#roster-template').onclick = function () {
      downloadFile('/api/roster/template', {}, '花名册导入模板.xlsx');
    };

    /** 带 token 下载二进制文件（模板 / 班级名单模板等） */
    async function downloadFile(path, query, filename) {
      try {
        var response = await fetch(buildUrl(path, query), { headers: { token: state.token } });
        if (!response.ok) throw new Error(httpErrorText(response.status));
        var blob = await response.blob();
        var a = document.createElement('a');
        a.href = URL.createObjectURL(blob);
        a.download = filename;
        a.click();
        setTimeout(function () { URL.revokeObjectURL(a.href); }, 60000);
      } catch (e) {
        toast(e.message || '下载失败', 'err');
      }
    }

    /**
     * 班级名单（v1.10）：学校统一维护，补录学生只能从这里选班级。
     * 支持按年级查看、新增、改名、删除、导入 Excel/CSV。
     */
    async function showClassList() {
      var grades = [];
      try {
        // 班级名单维护用「班级名单」视角：已维护但暂时没有学生的年级也要能管理
        grades = ((await request('/api/roster/grades', { query: { source: 'class' } })).grades) || [];
      } catch (e) { /* 忽略 */ }
      var currentGrade = ($('#roster-semester') && $('#roster-semester').value) ||
        (grades[0] && grades[0].grade) || '';

      openModal('班级名单',
        '<div class="toolbar toolbar-wrap">' +
          '<label class="field"><span>年级</span>' +
            '<input id="cl-grade" maxlength="30" list="cl-grade-list" value="' + esc(currentGrade) + '" placeholder="选择或输入年级，如 26级">' +
            '<datalist id="cl-grade-list">' +
              grades.map(function (g) { return '<option value="' + esc(g.grade) + '"></option>'; }).join('') +
            '</datalist></label>' +
          '<label class="field"><span>新增班级</span>' +
            '<div class="row-inline"><input id="cl-new-name" maxlength="100" placeholder="如 23化工工艺2班">' +
            '<button id="cl-add">新增</button></div></label>' +
          '<span class="spacer"></span>' +
          '<label class="field"><span>导入班级名单</span><input id="cl-file" type="file" accept=".xlsx,.xls,.csv,.txt"></label>' +
          '<button id="cl-import">导入</button>' +
          '<button id="cl-template">下载模板</button>' +
        '</div>' +
        '<div id="cl-table"><div class="loading">加载中...</div></div>' +
        '<div class="hint">班级由学校统一维护：补录学生时只能在名单里选，不能手输。'
          + '导入的表格只要有一列写班级全称即可，年级自动按班级名前两位识别（如 23化工工艺2班 → 23级）。'
          + '勾选多个班级可批量删除；班级里还有学生时默认拒绝，需要连学生一起清掉请用「连学生一起删除」。</div>',
        function () { return true; }, '关闭');

      async function load() {
        var grade = $('#cl-grade') ? $('#cl-grade').value : '';
        var box = $('#cl-table');
        if (!box) return;
        box.innerHTML = '<div class="loading">加载中...</div>';
        try {
          var data = await request('/api/roster/class-list', { query: { grade: grade } });
          var rows = (data && data.classes) || [];
          var selected = {};
          var totalStudents = rows.reduce(function (sum, c) { return sum + Number(c.studentCount || 0); }, 0);
          box.innerHTML =
            '<div class="batch-bar">' +
              '<label class="check-inline"><input type="checkbox" id="cl-check-all"> 全选本页（' + rows.length + ' 班 / ' + totalStudents + ' 人）</label>' +
              '<span class="hint inline" id="cl-selected-count">已选 0 个班级</span>' +
              '<span class="spacer"></span>' +
              '<button class="small danger" id="cl-batch-delete" disabled>批量删除</button>' +
              '<button class="small danger" id="cl-batch-delete-students" disabled>连学生一起删除</button>' +
            '</div>' +
            pageTable(['<input type="checkbox" id="cl-check-all-head">', 'ID', '年级', '班级', '在册人数', '操作'], rows, function (c) {
              return '<tr><td><input type="checkbox" class="cl-check" data-cid="' + c.id + '"></td>' +
                '<td>' + esc(c.id) + '</td><td>' + esc(c.grade) + '</td><td>' + esc(c.name) +
                '</td><td>' + esc(c.studentCount || 0) + '</td><td class="actions">' +
                '<button class="small" data-cact="rename" data-cid="' + c.id + '" data-name="' + esc(c.name) + '">改名</button>' +
                '<button class="small danger" data-cact="delete" data-cid="' + c.id + '" data-name="' + esc(c.name) + '">删除</button>' +
                '</td></tr>';
            }, '这个年级还没有班级名单，请在右上角导入或新增班级');

          function syncSelected() {
            var boxes = $$('#cl-table .cl-check');
            var checked = boxes.filter(function (b) { return b.checked; });
            selected = {};
            checked.forEach(function (b) { selected[b.getAttribute('data-cid')] = true; });
            var count = checked.length;
            var label = $('#cl-selected-count');
            if (label) label.textContent = '已选 ' + count + ' 个班级';
            ['#cl-batch-delete', '#cl-batch-delete-students'].forEach(function (sel) {
              var btn = $(sel);
              if (btn) btn.disabled = count === 0;
            });
            var all = $('#cl-check-all');
            if (all) all.checked = count > 0 && count === boxes.length;
            var allHead = $('#cl-check-all-head');
            if (allHead) allHead.checked = all ? all.checked : false;
          }

          function toggleAll(checked) {
            $$('#cl-table .cl-check').forEach(function (b) { b.checked = checked; });
            syncSelected();
          }

          var checkAll = $('#cl-check-all');
          if (checkAll) checkAll.onchange = function () { toggleAll(this.checked); };
          var checkAllHead = $('#cl-check-all-head');
          if (checkAllHead) checkAllHead.onchange = function () { toggleAll(this.checked); };
          $$('#cl-table .cl-check').forEach(function (b) { b.onchange = syncSelected; });

          /**
           * 批量删除班级
           *
           * @param {boolean} withStudents true 时连同该班学生（含学生账号与社团记录）一起清掉
           */
          async function batchDelete(withStudents) {
            var ids = Object.keys(selected).map(Number);
            if (!ids.length) return;
            var tip = withStudents
              ? '确认删除选中的 ' + ids.length + ' 个班级，并连班里所有学生（花名册、学生账号、社团成员、考勤记录）一起清掉？此操作不可恢复。'
              : '确认删除选中的 ' + ids.length + ' 个班级？班里还有学生时会跳过并提示。';
            confirmAction(tip, async function () {
              var result = await request('/api/roster/class-list/batch-delete', {
                method: 'POST', body: { ids: ids, withStudents: withStudents }
              });
              var skipped = result.skipped || [];
              var msg = '已删除 ' + (result.deleted || 0) + ' 个班级';
              if (withStudents) msg += '，清掉 ' + (result.students || 0) + ' 名学生';
              toast(msg);
              if (skipped.length) {
                openModal('部分班级未删除',
                  '<div class="hint">以下班级被跳过：<br>' +
                  skipped.slice(0, 30).map(function (s) {
                    return esc(s.name || s.id) + '：' + esc(s.reason || '未知原因');
                  }).join('<br>') + '</div>', function () { return true; }, '知道了');
              }
              load();
              loadSemesters();
            });
          }

          var batchBtn = $('#cl-batch-delete');
          if (batchBtn) batchBtn.onclick = function () { batchDelete(false); };
          var batchStudentsBtn = $('#cl-batch-delete-students');
          if (batchStudentsBtn) batchStudentsBtn.onclick = function () { batchDelete(true); };

          $$('#cl-table [data-cact]').forEach(function (btn) {
            btn.onclick = function () {
              var id = btn.getAttribute('data-cid');
              var name = btn.getAttribute('data-name');
              if (btn.getAttribute('data-cact') === 'delete') {
                return confirmAction('删除班级「' + name + '」？班里还有学生时不能删除。', async function () {
                  await request('/api/roster/class-list/' + id, { method: 'DELETE' });
                  toast('已删除');
                  load();
                });
              }
              var newName = window.prompt('修改班级名称', name);
              if (!newName || newName.trim() === name) return;
              withBusy(btn, function () {
                return request('/api/roster/class-list/' + id, {
                  method: 'PUT', body: { name: newName.trim() }
                }).then(function () {
                  toast('已改名，该班学生的班级信息已同步');
                  load();
                }).catch(function (e) { toast(e.message, 'err'); });
              });
            };
          });
        } catch (e) {
          box.innerHTML = '<div class="empty">' + esc(e.message) + '</div>';
        }
      }

      $('#cl-grade').onchange = load;
      $('#cl-grade').oninput = function () { load(); };
      $('#cl-add').onclick = function () {
        var btn = this;
        var grade = ($('#cl-grade').value || '').trim();
        var name = ($('#cl-new-name').value || '').trim();
        if (!grade) return toast('请先选择或输入年级（如 26级）', 'err');
        if (!name) return toast('请输入班级全称', 'err');
        withBusy(btn, function () {
          return request('/api/roster/class-list', { method: 'POST', body: { grade: grade, name: name } })
            .then(function () {
              toast('已新增班级');
              $('#cl-new-name').value = '';
              load();
              loadSemesters();
            }).catch(function (e) { toast(e.message, 'err'); });
        });
      };
      $('#cl-template').onclick = function () {
        downloadFile('/api/roster/class-list/template', {}, '班级名单模板.xlsx');
      };
      $('#cl-import').onclick = async function () {
        var input = $('#cl-file');
        if (!input.files || !input.files.length) return toast('请先选择班级名单文件', 'err');
        var fd = new FormData();
        fd.append('file', input.files[0]);
        var grade = $('#cl-grade').value;
        if (grade) fd.append('grade', grade);
        var btn = this;
        btn.disabled = true;
        btn.textContent = '导入中…';
        try {
          var data = await request('/api/roster/class-list/import', { method: 'POST', body: fd });
          toast('已导入 ' + data.created + ' 个班级' + (data.skipped ? '，跳过 ' + data.skipped + ' 个（已存在）' : ''));
          if ((data.errors || []).length) {
            openModal('班级导入提醒', '<div class="hint">以下行未导入：<br>' +
              data.errors.slice(0, 30).map(esc).join('<br>') + '</div>', function () { return true; }, '知道了');
          }
          load();
          loadSemesters();
          refreshClassGradeList();
        } catch (e) {
          toast(e.message, 'err');
        } finally {
          btn.disabled = false;
          btn.textContent = '导入';
        }
      };
      load();
    }

    /** 重新拉班级名单视角的年级，刷新「班级名单」弹窗的年级候选 */
    async function refreshClassGradeList() {
      try {
        var list = ((await request('/api/roster/grades', { query: { source: 'class' } })).grades) || [];
        var dl = $('#cl-grade-list');
        if (dl) {
          dl.innerHTML = list.map(function (g) { return '<option value="' + esc(g.grade) + '"></option>'; }).join('');
        }
      } catch (e) { /* 忽略 */ }
    }

    /** 把错误明细导出成 CSV（带 BOM，Excel 打开不乱码） */
    function downloadErrors(errors, prefix) {
      if (!errors || !errors.length) return;
      var lines = ['行号,班级,学号,姓名,原因'];
      errors.forEach(function (e) {
        lines.push([e.row, e.className, e.studentNo, e.realName, e.msg].map(function (v) {
          var text = v === null || v === undefined ? '' : String(v);
          return '"' + text.replace(/"/g, '""') + '"';
        }).join(','));
      });
      var blob = new Blob(['\uFEFF' + lines.join('\r\n')], { type: 'text/csv;charset=utf-8' });
      var a = document.createElement('a');
      a.href = URL.createObjectURL(blob);
      a.download = (prefix || '导入错误明细') + '-' + ymd(new Date(), false) + '.csv';
      a.click();
      setTimeout(function () { URL.revokeObjectURL(a.href); }, 60000);
    }

    /** 导入结果弹窗：成功/失败/更新条数 + 错误明细（可下载） */
    function showImportResult(data) {
      var errors = data.errors || [];
      var list = errors.slice(0, 30).map(function (e) {
        return '第 ' + esc(e.row) + ' 行：' + esc(e.msg) +
          (e.realName ? '（' + esc(e.className || '') + ' · ' + esc(e.realName) + '）' : '');
      }).join('<br>');
      openModal('导入结果',
        '<div class="kv">' +
        '<span class="k">年级</span><span class="v">' + esc(data.semester) + '</span>' +
        '<span class="k">读取行数</span><span class="v">' + esc(data.total) + ' 行' +
          (data.ignored ? '（另有 ' + esc(data.ignored) + ' 行汇总/标题已自动跳过）' : '') + '</span>' +
        '<span class="k">新增</span><span class="v">' + esc(data.created) + ' 人</span>' +
        '<span class="k">更新</span><span class="v">' + esc(data.updated) + ' 人</span>' +
        '<span class="k">失败</span><span class="v">' + esc(data.failed) + ' 人</span>' +
        '</div>' +
        (list
          ? '<div class="hint">失败明细（最多显示 30 条，共 ' + errors.length + ' 条）：<br>' + list + '</div>'
          : '<div class="hint">全部处理成功，没有失败行。</div>'),
        function () { return true; }, '关闭');
      var foot = $('#modal-foot-extra');
      if (foot && errors.length) {
        foot.innerHTML = '<button class="small" id="import-errors-download">下载错误明细</button>';
        $('#import-errors-download').onclick = function () { downloadErrors(errors, '花名册导入错误'); };
      }
      load();
    }

    /** 导入入口：先预览（读到了哪些列 / 会新增多少），确认后再真正写库 */
    $('#roster-import').onclick = async function () {
      var input = $('#roster-file');
      if (!input.files || !input.files.length) return toast('请先选择 Excel 或 CSV 文件', 'err');
      var file = input.files[0];
      var mode = $('#roster-mode').value;
      var semester = $('#roster-semester').value;
      var btn = this;
      btn.disabled = true;
      btn.textContent = '解析中…';

      function form() {
        var fd = new FormData();
        fd.append('file', file);
        fd.append('mode', mode);
        if (semester) fd.append('semester', semester);
        return fd;
      }

      try {
        var preview = await request('/api/roster/import', {
          method: 'POST', body: (function () { var fd = form(); fd.append('preview', 'true'); return fd; })()
        });

        var mappingText = Object.keys(preview.mapping || {}).map(function (field) {
          var label = { realName: '姓名', studentNo: '学号', className: '班级', gender: '性别', idCard: '身份证号', phone: '手机号' }[field] || field;
          return label + ' ← ' + preview.mapping[field];
        }).join('，');

        var gradeCount = preview.gradeCount || {};
        var gradeText = Object.keys(gradeCount).map(function (g) {
          return esc(g) + ' ' + esc(gradeCount[g]) + ' 人';
        }).join('，');
        var samples = (preview.samples || []).map(function (s) {
          return '<tr><td>' + esc(s.row) + '</td><td>' + esc(s.grade || '-') + '</td><td>' + esc(s.className) +
            '</td><td>' + esc(s.studentNo || '-') + '</td><td>' + esc(s.realName) + '</td><td>' + esc(s.gender || '-') +
            '</td><td>' + esc(s.phone || '-') + '</td><td>' + esc(s.status) + '</td></tr>';
        }).join('');

        var body = '<div class="kv">' +
          '<span class="k">文件格式</span><span class="v">' + esc(preview.format) +
            (preview.sheetCount > 1 ? '（共 ' + esc(preview.sheetCount) + ' 张表，已选「' + esc(preview.sheetName) + '」）' : '（' + esc(preview.sheetName) + '）') + '</span>' +
          '<span class="k">表头位置</span><span class="v">' +
            (preview.headerFound ? '第 ' + esc(preview.headerRowNo) + ' 行' : '未找到表头，已按常见顺序猜测') + '</span>' +
          '<span class="k">识别到的列</span><span class="v">' + esc(mappingText || '未识别') + '</span>' +
          '<span class="k">有效数据</span><span class="v">' + esc(preview.total) + ' 行' +
            (preview.ignored ? '（另有 ' + esc(preview.ignored) + ' 行已跳过）' : '') + '</span>' +
          '<span class="k">将处理</span><span class="v">新增 ' + esc(preview.willCreate) + ' 人，已存在 ' +
            esc(preview.willUpdate) + ' 人，读取有误 ' + esc(preview.invalid) + ' 行</span>' +
          (gradeText ? '<span class="k">年级分布</span><span class="v">' + gradeText + '</span>' : '') +
          '</div>' +
          ((preview.warnings || []).length
            ? '<div class="hint">' + preview.warnings.map(esc).join('<br>') + '</div>' : '') +
          (samples ? '<div class="table-wrap" style="max-height:260px;overflow:auto"><table><thead><tr>' +
            '<th>行号</th><th>年级</th><th>班级</th><th>学号</th><th>姓名</th><th>性别</th><th>手机号</th><th>状态</th>' +
            '</tr></thead><tbody>' + samples + '</tbody></table></div>' : '') +
          '<div class="hint inline">以上只是预览，还没有写入数据库。确认无误后点「确认导入」。' +
          (preview.invalid ? '读取有误的行不会被导入。' : '') + '</div>';

        openModal('导入预览：' + file.name, body, async function () {
          var data = await request('/api/roster/import', {
            method: 'POST', body: (function () { var fd = form(); return fd; })()
          });
          setTimeout(function () { showImportResult(data); }, 120);
          return true;
        }, '确认导入');
        if (preview.invalid) {
          var foot = $('#modal-foot-extra');
          if (foot) {
            foot.innerHTML = '<button class="small" id="preview-errors-download">下载错误明细</button>';
            $('#preview-errors-download').onclick = function () { downloadErrors(preview.errors, '花名册预览错误'); };
          }
        }
      } catch (e) {
        toast(e.message, 'err');
      } finally {
        btn.disabled = false;
        btn.textContent = '导入';
      }
    };

    await loadSemesters();
    await loadClasses();
    await loadTeamOptions();
    load();
  }

  /* ---------------- 毕业归档（v1.11.1） ---------------- */

  /**
   * 毕业学生批量清除 + 归档页
   *
   * <p>名单走和花名册一样的智能解析（Excel / CSV），先预览匹配结果再真正清除。
   * 清除后的数据进 graduated_archive 表，本页可查询、导出、恢复到花名册。
   */
  async function pageGraduates(main) {
    main.innerHTML = head('毕业归档', '按毕业名单批量清除学生：自动退出社团、从花名册消失，原始信息入库归档，随时查回',
      '<button id="grad-batches">按批次恢复</button>' +
      '<button id="grad-export">导出 CSV</button>' +
      '<button class="primary" id="grad-manual">手动批量清除</button>') +
      '<div class="card"><div class="toolbar toolbar-wrap">' +
        '<label class="field"><span>年级</span><select id="grad-semester"><option value="">全部年级</option></select></label>' +
        '<label class="field"><span>班级</span><input id="grad-class" maxlength="100" placeholder="班级（模糊）"></label>' +
        '<label class="field"><span>关键字</span><input id="grad-keyword" maxlength="100" placeholder="姓名 / 学号 / 手机号 / 原社团"></label>' +
        '<button id="grad-search">查询</button><span class="spacer"></span>' +
        '<label class="field" style="min-width:230px"><span>毕业学生名单（Excel / CSV）</span>' +
          '<input id="grad-file" type="file" accept=".xlsx,.xls,.csv,.txt"></label>' +
        '<label class="field"><span>清除原因</span><input id="grad-reason" maxlength="200" placeholder="如：2026 届毕业"></label>' +
        '<button id="grad-import">导入并清除</button>' +
      '</div><div class="hint">名单只要有「姓名 / 班级 / 学号 / 手机号」中的几列即可，按学号 → 班级+姓名 → 手机号匹配在册学生。' +
        '导入前先预览，确认后才写库；清除会移除学生账号与社团成员，<b>签到记录保留留档</b>。' +
        '每次清除按批次归档，可在「按批次恢复」里整批恢复。</div>' +
      '<div id="grad-summary" class="hint inline"></div>' +
      '<div id="grad-table"><div class="loading">加载中...</div></div></div>';

    var currentPage = 1;

    function query() {
      return {
        currentPage: currentPage,
        pageSize: 20,
        keyword: $('#grad-keyword').value.trim(),
        semester: $('#grad-semester').value,
        className: $('#grad-class').value.trim()
      };
    }

    /** v1.12.2：年级来自「在册花名册 + 已归档学生」实时聚合，导入 26 级/新归档年级会自动出现 */
    async function loadSemesters() {
      try {
        var selected = $('#grad-semester').value;
        var data = await request('/api/roster/graduate/grades');
        var list = (data && data.grades) || [];
        $('#grad-semester').innerHTML = '<option value="">全部年级</option>' + list.map(function (g) {
          var count = Number(g.archivedCount || 0);
          return '<option value="' + esc(g.grade) + '">' + esc(g.grade) +
            (count ? '（归档 ' + count + ' 人）' : '') + '</option>';
        }).join('');
        if (list.some(function (g) { return String(g.grade) === String(selected); })) {
          $('#grad-semester').value = selected;
        }
      } catch (e) { /* 下拉加载失败不影响查询 */ }
    }

    async function load() {
      try {
        var data = await request('/api/roster/graduate/list', { query: query() });
        var rows = data.records || [];
        $('#grad-summary').textContent = '共 ' + num(data.total) + ' 名已归档学生';
        $('#grad-table').innerHTML = pageTable(
          ['ID', '年级', '班级', '学号', '姓名', '性别', '手机号', '原社团', '清除原因', '清除时间', '操作人', '操作'],
          rows, function (r) {
            return '<tr><td>' + esc(r.id) + '</td><td>' + esc(r.semester || '-') + '</td><td>' +
              esc(r.className || '-') + '</td><td>' + esc(r.studentNo || '-') + '</td><td>' +
              esc(r.realName || '-') + '</td><td>' + esc(r.gender || '-') + '</td><td>' +
              esc(r.phone || '-') + '</td><td>' + esc(r.teamNames || '未加入社团') + '</td><td>' +
              esc(r.reason || '-') + '</td><td>' + esc(fmt(r.archivedAt)) + '</td><td>' +
              esc(r.archivedByName || '-') + '</td><td class="actions">' +
              '<button class="small" data-act="restore" data-id="' + r.id + '">恢复到花名册</button>' +
              '<button class="small danger" data-act="purge" data-id="' + r.id + '">彻底删除</button></td></tr>';
          }, '暂无毕业归档记录：导入毕业名单或手动勾选学生后，这里会保留他们的原始信息') +
          pager(data, function (page) { currentPage = page; load(); });
        // 归档/恢复会改变年级集合，列表每次刷新都同步一次下拉
        loadSemesters();

        $$('#grad-table [data-act]').forEach(function (btn) {
          btn.onclick = function () {
            var id = btn.getAttribute('data-id');
            var act = btn.getAttribute('data-act');
            if (act === 'restore') {
              return confirmAction('确认把该学生恢复到花名册？原社团身份也会一并恢复。', async function () {
                var result = await request('/api/roster/graduate/' + id + '/restore', { method: 'POST' });
                toast('已恢复「' + (result.realName || '') + '」，社团 ' + (result.restoredMembers || 0) + ' 个');
                load();
              });
            }
            confirmDanger({
              title: '彻底删除归档',
              message: '删除后该学生的归档信息将无法找回，确认继续？',
              requireText: '彻底删除',
              confirmText: '确认彻底删除',
              action: async function () {
                await request('/api/roster/graduate/' + id, { method: 'DELETE' });
                toast('已彻底删除');
                load();
              }
            });
          };
        });
      } catch (e) { $('#grad-table').innerHTML = '<div class="empty">' + esc(e.message) + '</div>'; }
    }

    $('#grad-search').onclick = function () { currentPage = 1; load(); };
    $('#grad-keyword').onkeydown = function (e) { if (e.key === 'Enter') $('#grad-search').click(); };

    /** 按批次恢复（v1.12）：每次清除生成一个批次号，可整批一键恢复 */
    $('#grad-batches').onclick = async function () {
      var btn = this;
      btn.disabled = true;
      try {
        var batches = await request('/api/roster/graduate/batches');
        var body = batches && batches.length
          ? '<div class="table-wrap"><table><thead><tr><th>批次号</th><th>清除时间</th><th>人数</th><th>原因</th><th>操作人</th><th>操作</th></tr></thead><tbody>' +
            batches.map(function (b) {
              return '<tr><td class="mono">' + esc(b.batchId) + '</td><td>' + esc(fmt(b.archivedAt)) + '</td><td>' +
                esc(b.count) + '</td><td>' + esc(b.reason || '-') + '</td><td>' + esc(b.archivedByName || '-') + '</td>' +
                '<td class="actions"><button class="small" data-batch="' + esc(b.batchId) + '">整批恢复</button></td></tr>';
            }).join('') + '</tbody></table></div>'
          : '<div class="empty">还没有批次归档记录（v1.12 之前的旧归档没有批次号，可在下方表格逐条恢复）</div>' +
            '<div class="hint">整批恢复会把该批次全部学生恢复到花名册并重建社团身份；已恢复的批次自动消失。</div>';
        openModal('归档批次（' + (batches ? batches.length : 0) + ' 个）', body, async function () {
          return false;
        }, '关闭');
        $$('#modal-root [data-batch]').forEach(function (rowBtn) {
          rowBtn.onclick = function () {
            var batchId = rowBtn.getAttribute('data-batch');
            confirmAction('确认整批恢复该批次的全部学生到花名册？原社团身份也会一并恢复。', async function () {
              var result = await request('/api/roster/graduate/batch/' + encodeURIComponent(batchId) + '/restore',
                { method: 'POST' });
              toast('批次 ' + batchId + ' 已恢复 ' + (result.restored || 0) + ' 人' +
                ((result.skipped || []).length ? '，跳过 ' + result.skipped.length + ' 人' : ''));
              // 关闭确认弹窗及其外层的归档批次弹窗
              closeAllModals();
              load();
            });
          };
        });
      } catch (e) {
        toast(e.message, 'err');
      } finally {
        btn.disabled = false;
      }
    };

    $('#grad-export').onclick = function () {
      var q = query();
      delete q.currentPage; delete q.pageSize;
      var url = buildUrl('/api/roster/graduate/export', q);
      fetch(url, { headers: { token: state.token } })
        .then(function (r) { if (!r.ok) throw new Error('导出失败'); return r.blob(); })
        .then(function (blob) { saveBlob(blob, '毕业归档.csv'); toast('已导出归档名单'); })
        .catch(function (e) { toast(e.message, 'err'); });
    };

    /** 导入毕业名单：先解析预览，确认后真正清除并归档 */
    $('#grad-import').onclick = async function () {
      var input = $('#grad-file');
      if (!input.files || !input.files.length) return toast('请先选择毕业学生名单', 'err');
      var file = input.files[0];
      var semester = $('#grad-semester').value;
      var reason = $('#grad-reason').value.trim();
      var btn = this;
      btn.disabled = true;
      btn.textContent = '解析中…';
      function form() {
        var fd = new FormData();
        fd.append('file', file);
        if (semester) fd.append('semester', semester);
        if (reason) fd.append('reason', reason);
        return fd;
      }
      try {
        var fd = form();
        fd.append('preview', 'true');
        // 预览接口不需要 preview 参数，但保留 FormData 构造一致性
        fd.delete('preview');
        var preview = await request('/api/roster/graduate/preview', { method: 'POST', body: fd });
        var samples = (preview.samples || []).map(function (s) {
          return '<tr><td>' + esc(s.row) + '</td><td>' + esc(s.realName || '-') + '</td><td>' +
            esc(s.className || '-') + '</td><td>' + esc(s.studentNo || '-') + '</td><td>' +
            esc(s.semester || '-') + '</td><td>' + esc(s.status) + '</td></tr>';
        }).join('');
        var body = '<div class="kv">' +
          '<span class="k">识别到的列</span><span class="v">' +
            esc(Object.keys(preview.mapping || {}).join('、') || '未识别') + '</span>' +
          '<span class="k">名单行数</span><span class="v">' + esc(preview.total) + '</span>' +
          '<span class="k">可清除</span><span class="v">' + esc(preview.matched) + ' 人</span>' +
          '<span class="k">跳过</span><span class="v">' + esc(preview.unmatched || 0) + ' 人未匹配，' +
            esc(preview.already || 0) + ' 人已归档</span>' +
          '</div>' +
          ((preview.warnings || []).length ? '<div class="hint">' + preview.warnings.map(esc).join('<br>') + '</div>' : '') +
          (samples ? '<div class="table-wrap" style="max-height:280px;overflow:auto"><table><thead><tr>' +
            '<th>行号</th><th>姓名</th><th>班级</th><th>学号</th><th>匹配年级</th><th>结果</th>' +
            '</tr></thead><tbody>' + samples + '</tbody></table></div>' : '') +
          '<div class="hint">确认后会把匹配到的学生按批次归档，并从花名册与社团成员中清除；' +
            '签到记录保留留档，之后该生不在社团自然不再产生新签到。</div>';
        openModal('毕业清除预览：' + file.name, body, async function () {
          var data = await request('/api/roster/graduate/import', { method: 'POST', body: form() });
          toast('已归档 ' + (data.archived || 0) + ' 人' +
            (data.skipped ? '，跳过 ' + data.skipped + ' 人' : ''));
          setTimeout(load, 150);
          return true;
        }, '确认清除并归档');
      } catch (e) {
        toast(e.message, 'err');
      } finally {
        btn.disabled = false;
        btn.textContent = '导入并清除';
      }
    };

    /** 手动从花名册勾选：便于只有几个毕业生、懒得做表的情况 */
    $('#grad-manual').onclick = function () {
      var picked = {};
      var body = '<div class="hint">先搜索，再勾选要毕业清除的学生（最多显示 100 人）。</div>' +
        '<div class="row-inline"><input id="grad-pick-keyword" maxlength="100" placeholder="姓名 / 班级 / 学号 / 手机号">' +
        '<button id="grad-pick-search">搜索</button></div>' +
        '<div id="grad-pick-list" class="batch-add-list"><div class="loading">加载中...</div></div>' +
        '<label class="field"><span>清除原因</span><input id="grad-pick-reason" maxlength="200" placeholder="如：2026 届毕业"></label>';

      openModal('手动批量毕业归档', body, async function () {
        var ids = Object.keys(picked).map(Number).filter(function (id) { return id > 0; });
        if (!ids.length) { toast('请先勾选学生', 'err'); return false; }
        var data = await request('/api/roster/graduate/batch', {
          method: 'POST',
          body: { ids: ids, reason: $('#grad-pick-reason').value.trim() || '手动批量清除' }
        });
        toast('已归档 ' + (data.archived || 0) + ' 人');
        setTimeout(load, 150);
        return true;
      }, '确认清除并归档');

      async function search() {
        var box = $('#grad-pick-list');
        if (!box) return;
        box.innerHTML = '<div class="loading">加载中...</div>';
        try {
          var keyword = ($('#grad-pick-keyword').value || '').trim();
          var data = await request('/api/roster/list', {
            query: { currentPage: 1, pageSize: 100, keyword: keyword || undefined }
          });
          var rows = data.records || [];
          box.innerHTML = rows.length ? rows.map(function (r) {
            return '<label class="batch-add-row"><input type="checkbox" data-roster="' + r.id + '"' +
              (picked[r.id] ? ' checked' : '') + '><span class="name">' + esc(r.realName) + '</span>' +
              '<span class="cls">' + esc(r.className || '-') + '</span>' +
              '<span class="cls">' + esc(r.studentNo || '') + '</span></label>';
          }).join('') : '<div class="empty">没有匹配的学生</div>';
          $$('#grad-pick-list input[type=checkbox]').forEach(function (box2) {
            box2.onchange = function () {
              var id = box2.getAttribute('data-roster');
              if (box2.checked) picked[id] = true; else delete picked[id];
            };
          });
        } catch (e) { box.innerHTML = '<div class="empty">' + esc(e.message) + '</div>'; }
      }
      $('#grad-pick-search').onclick = search;
      $('#grad-pick-keyword').onkeydown = function (e) { if (e.key === 'Enter') search(); };
      search();
    };

    await loadSemesters();
    load();
  }

  /* ---------------- 考勤管理 ---------------- */

  async function pageAttendance(main) {
    main.innerHTML = head('考勤管理', '默认列出全部社团正在签到的场次，可勾选多个社团一起看',
      '<button class="primary" id="attendance-add">发起考勤</button>') +
      '<div class="card"><div class="toolbar toolbar-wrap">' +
        '<label class="field" style="min-width:280px"><span>社团（可多选）</span>' +
          '<div class="multi-select" id="att-team-box">' +
            '<button type="button" class="multi-trigger" id="att-team-toggle">全部社团</button>' +
            '<div class="multi-panel" id="att-team-panel" hidden></div>' +
          '</div>' +
        '</label>' +
        '<label class="field inline-check"><span>只看正在签到</span>' +
          '<input type="checkbox" id="att-only-live" checked></label>' +
        '<span class="spacer"></span>' +
        '<button id="attendance-search">刷新</button>' +
      '</div>' +
      '<div id="attendance-summary" class="hint inline"></div>' +
      '<div id="attendance-table"><div class="loading">加载中...</div></div></div>';

    var teams = [];
    var panel = $('#att-team-panel');

    function syncTrigger() {
      var picked = readSelectedIds();
      var trigger = $('#att-team-toggle');
      if (!trigger) return;
      if (!picked.length) {
        trigger.textContent = '全部社团（' + teams.length + '）';
      } else if (picked.length === 1) {
        var hit = teams.find(function (t) { return String(t.id) === String(picked[0]); });
        trigger.textContent = hit ? hit.name : '已选 1 个社团';
      } else {
        trigger.textContent = '已选 ' + picked.length + ' 个社团';
      }
    }

    function readSelectedIds() {
      return $$('#att-team-panel .att-team:checked').map(function (box) { return box.value; });
    }

    try {
      var data = await request('/api/team/list', { query: { currentPage: 1, pageSize: 500 } });
      teams = data.records || [];
      panel.innerHTML = '<label class="multi-item"><input type="checkbox" id="att-all" checked> 全部社团</label>' +
        teams.map(function (t) {
          return '<label class="multi-item"><input type="checkbox" class="att-team" value="' + esc(t.id) + '"> ' +
            esc(t.name) + '</label>';
        }).join('');
      $('#att-all').onchange = function () {
        var on = this.checked;
        $$('#att-team-panel .att-team').forEach(function (box) { box.checked = false; });
        if (on) load();
        syncTrigger();
      };
      $$('#att-team-panel .att-team').forEach(function (box) {
        box.onchange = function () {
          var any = readSelectedIds().length > 0;
          $('#att-all').checked = !any;
          syncTrigger();
          load();
        };
      });
      syncTrigger();
    } catch (e) {
      panel.innerHTML = '<div class="empty">社团列表加载失败</div>';
    }

    $('#att-team-toggle').onclick = function (e) {
      e.stopPropagation();
      panel.hidden = !panel.hidden;
    };
    document.addEventListener('click', function closePanel(ev) {
      var box = $('#att-team-box');
      if (!box) {
        document.removeEventListener('click', closePanel);
        return;
      }
      if (!box.contains(ev.target)) panel.hidden = true;
    });

    async function load() {
      var teamIds = readSelectedIds().join(',');
      var onlyLive = $('#att-only-live').checked;
      $('#attendance-table').innerHTML = '<div class="loading">加载中...</div>';
      try {
        var sessions = await request('/api/attendance/sessions', {
          query: { teamIds: teamIds || undefined, status: onlyLive ? 1 : undefined, currentPage: 1, pageSize: 100 }
        });
        var rows = sessions.records || [];
        var liveCount = rows.filter(function (s) { return Number(s.status) === 1; }).length;
        $('#attendance-summary').textContent = '共 ' + rows.length + ' 场' +
          (onlyLive ? '（全部为进行中）' : '，其中进行中 ' + liveCount + ' 场');
        $('#attendance-table').innerHTML = pageTable(
          ['ID', '社团', '标题', '开始时间', '结束时间', '签到人数', '状态', '操作'], rows, function (s) {
            return '<tr><td>' + esc(s.id) + '</td><td>' + esc(s.teamName || '-') +
              '</td><td>' + esc(s.title || '-') + '</td><td>' + esc(fmt(s.startTime)) +
              '</td><td>' + esc(fmt(s.endTime)) + '</td><td>' + esc(s.signed !== undefined ? s.signed : '-') +
              '</td><td>' + (Number(s.status) === 1 ? '<span class="badge good">进行中</span>' : '<span class="badge">已结束</span>') +
              '</td><td class="actions"><button class="small" data-act="detail" data-id="' + s.id + '">名单</button>' +
              (Number(s.status) === 1 ? '<button class="small danger" data-act="close" data-id="' + s.id + '">结束</button>' : '') +
              '</td></tr>';
          }, onlyLive ? '当前没有正在签到的场次' : '暂无考勤场次');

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
      var seq = modalSeq;
      var hadModal = !!topModal();
      try {
        var d = await request('/api/attendance/session/' + id);
        if (hadModal ? !modalStillActive(seq) : !!topModal()) return;
        var members = d.members || [];
        // 已结束或已过结束时间的场次一律只读：不展示签到码、二维码和手动点名按钮
        var active = Number(d.status) === 1 &&
          (!d.endTime || !d.serverTime || String(d.endTime) > String(d.serverTime));
        var body =
          '<div class="kv">' +
            (active
              ? '<span class="k">签到码</span><span class="v"><strong>' + esc(d.code) + '</strong></span>'
              : '<span class="k">状态</span><span class="v"><span class="badge">已结束（只读）</span></span>') +
            '<span class="k">已签到</span><span class="v">' + esc(d.signed) + '</span>' +
            '<span class="k">开始 / 结束</span><span class="v">' + esc(fmt(d.startTime)) + ' ~ ' + esc(fmt(d.endTime)) + '</span></div>' +
          (active
            ? '<div class="qr-box"><div id="qr-image" class="loading">二维码生成中...</div>' +
              '<div class="hint">成员可用手机客户端扫码或输入签到码 ' + esc(d.code) + ' 签到；管理员也可在此直接点名。</div></div>'
            : '<div class="hint">该场次已结束，签到码与二维码已失效，点名结果不可再修改。</div>') +
          pageTable(
            active ? ['姓名', '班级', '状态', '签到时间', '点名'] : ['姓名', '班级', '状态', '签到时间'],
            members, function (m) {
              var status = attendanceBadge(m.status);
              var cells = '<td>' + esc(m.nickName || '-') + '</td><td>' + esc(m.className || '-') + '</td><td>' + status +
                '</td><td>' + esc(m.checkinTime || '-') + '</td>';
              if (!active) return '<tr>' + cells + '</tr>';
              var acts = '<button class="small" data-mark="1" data-uid="' + m.userId + '">出勤</button>' +
                '<button class="small" data-mark="2" data-uid="' + m.userId + '">迟到</button>' +
                '<button class="small" data-mark="3" data-uid="' + m.userId + '">请假</button>';
              return '<tr>' + cells + '<td class="actions">' + acts + '</td></tr>';
            }, '暂无成员');
        // 点名后刷新名单：替换当前弹窗而非在栈上叠加，同时保留滚动位置
        openModal('考勤名单：' + (d.title || id), body, function () { return true; },
          '关闭', undefined, false, hadModal);
        if (!active) return;
        loadQrCode(id, modalSeq);

        $$('#modal-root [data-mark]').forEach(function (btn) {
          btn.onclick = async function () {
            var uid = btn.getAttribute('data-uid');
            var status = btn.getAttribute('data-mark');
            withBusy(btn, async function () {
              try {
                await request('/api/attendance/session/' + id + '/manual', {
                  method: 'POST',
                  body: { userId: Number(uid), status: Number(status) }
                });
                toast('已标记');
                await showSession(id);
              } catch (e) {
                toast(e.message, 'err');
              }
            });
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
        var seq = modalSeq;
        var data = await request('/api/attendance/session', { method: 'POST', body: payload });
        if (!modalStillActive(seq)) return;
        toast('考勤已发起');
        load();
        // 展示签到码 + 二维码：成员可用手机客户端扫码或输入签到码
        openModal('签到码与二维码',
          '<div class="kv"><span class="k">签到码</span><span class="v"><strong>' + esc(data.code) +
          '</strong></span><span class="k">有效期至</span><span class="v">' + esc(data.expireTime) + '</span></div>' +
          '<div class="qr-box"><div id="qr-image" class="loading">二维码生成中...</div>' +
          '<div class="hint">成员用手机客户端「扫码签到」扫描此码即可签到；也可以直接输入签到码 ' + esc(data.code) + '</div></div>',
          function () { return true; }, '知道了');
        loadQrCode(data.id, modalSeq);
      });
    };

    $('#attendance-search').onclick = load;
    load();
  }

  /**
   * 加载考勤二维码（需带 token 头，所以走 fetch + blob 而不是 <img src>）
   */
  async function loadQrCode(sessionId, seq) {
    var box = $('#qr-image');
    if (!box) return;
    seq = seq || modalSeq;
    try {
      var response = await fetch(buildUrl('/api/attendance/session/' + sessionId + '/qrcode', {}), {
        headers: { token: state.token }
      });
      if (!response.ok) throw new Error('HTTP ' + response.status);
      var blob = await response.blob();
      if (!modalStillActive(seq) || !box.isConnected || box !== $('#qr-image')) return;
      var url = URL.createObjectURL(blob);
      box.className = '';
      box.innerHTML = '<img alt="考勤二维码" src="' + url + '">';
    } catch (e) {
      if (!modalStillActive(seq) || !box.isConnected) return;
      box.className = 'empty';
      box.textContent = '二维码加载失败：' + (e.message || e);
    }
  }

  /* ---------------- 申请审批 ---------------- */

  async function pageApplications(main) {
    main.innerHTML = head('申请审批', '入社、建社、退社申请审批；建社申请只作记录，社团由管理员在「社团管理」手动新建',
      '') +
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
            // v1.13：建社申请不再自动建社团，任何状态的记录都可以直接删除。
            actions += '<button class="small" data-act="edit" data-id="' + r.id + '">编辑</button>' +
              '<button class="small danger" data-act="delete" data-id="' + r.id + '">删除</button>';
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
            confirmAction('确认' + label + '该申请？' + (act === 'approve' && kind === 'team' ? '通过后不会自动建社团，请再到「社团管理」手动新建。' : ''), async function () {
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
    load();
  }

  /* ---------------- 考勤报表 ---------------- */

  async function pageReports(main) {
    var teams = [];
    try { teams = await getTeams(); } catch (e) { /* 忽略 */ }

    main.innerHTML = head('考勤报表', '选好时间与社团，直接导出每次出勤的逐人明细（含场次统计），无需手动生成报表') +
      '<div class="card"><h3>出勤导出' + helpTip('按「社团 × 每场考勤」导出：标题是社团名 + 年月日时分，接着是该场统计，再列每位成员的出勤状态') + '</h3>' +
        '<div class="toolbar toolbar-wrap">' +
          '<label class="field"><span>开始日期</span><input id="att-from" type="date"></label>' +
          '<label class="field"><span>结束日期</span><input id="att-to" type="date"></label>' +
          '<label class="field"><span>社团' + helpTip('选「全部社团」会按社团、场次依次排在同一个 Excel 里') +
            '</span><select id="att-team">' +
            teamOptions(teams, true).map(function (o) {
              return '<option value="' + esc(o.value) + '">' + esc(o.label) + '</option>';
            }).join('') + '</select></label>' +
          '<button class="primary" id="att-export" title="直接导出 Excel，不需要先生成报表">导出出勤明细（xlsx）</button>' +
        '</div>' +
        '<div id="att-export-hint" class="hint inline">导出内容：社团名称、场次时间（某年某月某日某时某分）、每位成员的成员/社长/老师角色与出勤状态，以及该场应到/实到/迟到/缺勤/请假/出勤率。</div>' +
      '</div>' +
      '<div class="card" hidden><h3>手动生成</h3>' +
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
      '<div class="card" hidden><h3>报表记录</h3><div id="report-table"><div class="loading">加载中...</div></div></div>' +
      '<div class="card"><h3>个人考勤档案</h3>' +
        '<div class="toolbar toolbar-wrap">' +
          '<label class="field" style="min-width:220px"><span>姓名 / 手机号 / 班级</span>' +
            '<input id="profile-keyword" maxlength="100" placeholder="如 张三 / 13800000000 / 24计算机1班"></label>' +
          '<label class="field"><span>开始日期</span><input id="profile-from" type="date"></label>' +
          '<label class="field"><span>结束日期</span><input id="profile-to" type="date"></label>' +
          '<button id="profile-search">查询档案</button>' +
          '<button class="small" id="profile-export" disabled>导出档案（CSV）</button>' +
        '</div>' +
        '<div id="profile-box" class="hint inline">查一个人在某段时间内每一场考勤的出勤情况，用于评优、请假核对、家长问询。</div>' +
      '</div>' +
      '<div class="card"><h3>连续缺勤预警</h3>' +
        '<div class="toolbar toolbar-wrap">' +
          '<label class="field"><span>社团</span><select id="warn-team">' +
            teamOptions(teams, false).map(function (o) {
              return '<option value="' + esc(o.value) + '">' + esc(o.label) + '</option>';
            }).join('') + '</select></label>' +
          '<label class="field"><span>开始日期</span><input id="warn-from" type="date"></label>' +
          '<label class="field"><span>结束日期</span><input id="warn-to" type="date"></label>' +
          '<label class="field"><span>连续缺勤≥</span><input id="warn-streak" type="number" min="1" max="20" value="3" style="width:70px"></label>' +
          '<button id="warn-search">生成预警名单</button>' +
          '<button class="small" id="warn-export" disabled>导出名单（CSV）</button>' +
        '</div>' +
        '<div id="warn-box" class="hint inline">按最近场次倒序数连续缺勤场次，超过阈值的人自动进榜，方便社长/指导教师逐个跟进。</div>' +
      '</div>';

    var today = new Date();
    var lastWeek = new Date(today.getTime() - 7 * 24 * 3600 * 1000);
    $('#att-from').value = ymd(lastWeek, false);
    $('#att-to').value = ymd(today, false);
    $('#att-export').onclick = function () {
      var btn = this;
      btn.disabled = true;
      toast('正在生成 Excel…');
      fetch(buildUrl('/api/report/attendance-export', {
        from: $('#att-from').value, to: $('#att-to').value, teamId: $('#att-team').value
      }), { headers: { token: state.token } })
        .then(function (r) {
          if (!r.ok) throw new Error(httpErrorText(r.status));
          var disposition = r.headers.get('Content-Disposition') || '';
          var name = '出勤明细.xlsx';
          var star = /filename\*=UTF-8''([^;]+)/i.exec(disposition);
          var plain = /filename="([^"]+)"/i.exec(disposition);
          if (star) name = decodeURIComponent(star[1]);
          else if (plain) name = decodeURIComponent(plain[1]);
          return r.blob().then(function (blob) { return { blob: blob, name: name }; });
        })
        .then(function (result) {
          saveBlob(result.blob, result.name);
          toast('已导出 ' + result.name);
        })
        .catch(function (e) { toast(e.message, 'err'); })
        .finally(function () { btn.disabled = false; });
    };
    // v1.11 个人档案 / 缺勤预警默认近 30 天
    var monthAgo = new Date(today.getTime() - 30 * 24 * 3600 * 1000);
    ['#profile-from', '#warn-from'].forEach(function (sel) { $(sel).value = ymd(monthAgo, false); });
    ['#profile-to', '#warn-to'].forEach(function (sel) { $(sel).value = ymd(today, false); });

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

    $('#report-generate').onclick = function () {
      withBusy(this, async function () {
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
      });
    };

    var reportPage = 1;
    var selectedReports = {};

    async function loadReports() {
      try {
        var data = await request('/api/report/list', { query: { currentPage: reportPage, pageSize: 15 } });
        var rows = data.records || [];
        selectedReports = {};
        $('#report-table').innerHTML =
          '<div class="batch-bar" id="report-batch-bar">' +
            '<label class="check-inline"><input type="checkbox" id="report-check-all"> 全选本页</label>' +
            '<span class="hint inline" id="report-selected-count">已选 0 份</span>' +
            '<span class="spacer"></span>' +
            '<button class="small" id="report-batch-export" disabled>批量导出（xlsx）</button>' +
            (isAdmin() ? '<button class="small danger" id="report-batch-delete" disabled>批量删除</button>' : '') +
          '</div>' +
          pageTable(
            ['<input type="checkbox" id="report-check-all-head">', 'ID', '社团', '周期类型', '开始', '结束', '生成时间', '操作'],
            rows, function (r) {
              return '<tr><td><input type="checkbox" class="report-check" data-id="' + r.id + '"></td>' +
                '<td>' + esc(r.id) + '</td><td>' + esc(r.teamName || '-') + '</td><td>' + esc(r.periodType) +
                '</td><td>' + esc(fmt(r.periodStart)) + '</td><td>' + esc(fmt(r.periodEnd)) + '</td><td>' +
                esc(fmt(r.createTime)) + '</td><td class="actions">' +
                '<button class="small" data-act="detail" data-id="' + r.id + '">明细</button>' +
                '<button class="small primary" data-act="export" data-id="' + r.id + '">导出</button>' +
                (isAdmin() ? '<button class="small danger" data-act="delete" data-id="' + r.id + '">删除</button>' : '') +
                '</td></tr>';
            }, '暂无报表，先在上方手动生成') + pager(data, function (page) { reportPage = page; loadReports(); });

        function syncSelected() {
          var boxes = $$('#report-table .report-check');
          var checked = boxes.filter(function (b) { return b.checked; });
          selectedReports = {};
          checked.forEach(function (b) { selectedReports[b.getAttribute('data-id')] = true; });
          var count = checked.length;
          var label = $('#report-selected-count');
          if (label) label.textContent = '已选 ' + count + ' 份';
          var exportBtn = $('#report-batch-export');
          if (exportBtn) exportBtn.disabled = count === 0;
          var delBtn = $('#report-batch-delete');
          if (delBtn) delBtn.disabled = count === 0;
          var all = $('#report-check-all');
          if (all) all.checked = count > 0 && count === boxes.length;
          var allHead = $('#report-check-all-head');
          if (allHead) allHead.checked = all ? all.checked : false;
        }

        function toggleAll(checked) {
          $$('#report-table .report-check').forEach(function (b) { b.checked = checked; });
          syncSelected();
        }

        var checkAll = $('#report-check-all');
        if (checkAll) checkAll.onchange = function () { toggleAll(this.checked); };
        var checkAllHead = $('#report-check-all-head');
        if (checkAllHead) checkAllHead.onchange = function () { toggleAll(this.checked); };
        $$('#report-table .report-check').forEach(function (b) { b.onchange = syncSelected; });

        var exportBtn = $('#report-batch-export');
        if (exportBtn) {
          exportBtn.onclick = function () {
            var ids = Object.keys(selectedReports).map(Number);
            if (!ids.length) return;
            exportReports(ids);
          };
        }

        var delBtn = $('#report-batch-delete');
        if (delBtn) {
          delBtn.onclick = function () {
            var ids = Object.keys(selectedReports).map(Number);
            if (!ids.length) return;
            confirmAction('确认删除选中的 ' + ids.length + ' 份报表快照？删除后不可恢复（可重新生成）。', async function () {
              var result = await request('/api/report/batch-delete', { method: 'POST', body: { ids: ids } });
              toast('已删除 ' + (result.deleted || 0) + ' 份报表');
              loadReports();
            });
          };
        }

        $$('#report-table [data-act]').forEach(function (btn) {
          btn.onclick = async function () {
            var id = btn.getAttribute('data-id');
            var act = btn.getAttribute('data-act');
            if (act === 'export') {
              exportReports([Number(id)]);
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
              await showReportDetail(id);
            } catch (e) { toast(e.message, 'err'); }
          };
        });
      } catch (e) { $('#report-table').innerHTML = '<div class="empty">' + esc(e.message) + '</div>'; }
    }

    /**
     * 导出报表（v1.11：xlsx 三层 sheet）
     *
     * @param {number[]} ids 报表ID列表；1 份走单份导出，多份走批量导出
     */
    function exportReports(ids) {
      if (!ids || !ids.length) return;
      var single = ids.length === 1;
      var url = single ? buildUrl('/api/report/' + ids[0] + '/export', {})
        : buildUrl('/api/report/batch-export', {});
      var options = single
        ? { headers: { token: state.token } }
        : {
          method: 'POST',
          headers: { token: state.token, 'Content-Type': 'application/json' },
          body: JSON.stringify({ ids: ids })
        };
      toast('正在生成 Excel…');
      fetch(url, options)
        .then(function (r) {
          if (!r.ok) throw new Error('导出失败（HTTP ' + r.status + '）');
          var disposition = r.headers.get('Content-Disposition') || '';
          var name = '考勤报表.xlsx';
          var star = /filename\*=UTF-8''([^;]+)/i.exec(disposition);
          var plain = /filename="([^"]+)"/i.exec(disposition);
          if (star) name = decodeURIComponent(star[1]);
          else if (plain) name = decodeURIComponent(plain[1]);
          return r.blob().then(function (blob) { return { blob: blob, name: name }; });
        })
        .then(function (result) {
          saveBlob(result.blob, result.name);
          toast('已导出 ' + (single ? '1 份' : ids.length + ' 份') + '报表');
        })
        .catch(function (e) { toast(e.message, 'err'); });
    }

    /**
     * 报表明细（v1.11：成员汇总 + 场次逐人明细两层）
     */
    async function showReportDetail(id) {
      var detail = await request('/api/report/detail/' + id);
      var report = detail.report || {};
      var items = detail.items || [];
      var sessionRows = [];
      try {
        sessionRows = await request('/api/report/session-details', {
          query: { teamId: report.teamId, from: ymd(new Date(report.periodStart), true),
            to: ymd(new Date(report.periodEnd), true) }
        }) || [];
      } catch (e) { /* 场次明细失败不影响成员汇总展示 */ }

      var sessionHtml = sessionRows.length
        ? '<div class="row-inline" style="margin-top:16px"><h3 style="margin:0">场次逐人明细（' + sessionRows.length + ' 行）</h3>' +
          '<button class="small" id="session-export">导出签到明细</button></div>' +
          '<div class="table-wrap table-scroll"><table><thead><tr>' +
            ['场次时间', '场次名称', '班级', '姓名', '手机号', '角色', '出勤状态', '签到时间', '签到方式']
              .map(function (c) { return '<th>' + esc(c) + '</th>'; }).join('') +
          '</tr></thead><tbody>' +
          sessionRows.map(function (m) {
            var cls = Number(m.status) === 3 ? ' class="row-bad"' : (Number(m.status) === 2 ? ' class="row-warn"' : '');
            return '<tr' + cls + '><td>' + esc(m.startTime || '-') + '</td><td>' + esc(m.sessionTitle || '-') +
              '</td><td>' + esc(m.className || '-') + '</td><td>' + esc(m.nickName || '-') + '</td><td>' +
              esc(m.phone || '-') + '</td><td>' + esc(roleLabel(m.role)) + '</td><td>' + esc(m.statusText || '-') +
              '</td><td>' + esc(m.checkinTime || '-') + '</td><td>' + esc(m.methodText || '-') + '</td></tr>';
          }).join('') + '</tbody></table></div>'
        : '<div class="hint" style="margin-top:16px">该周期内没有可展开的场次明细（可能场次已被清理）</div>';

      openModal('报表明细 #' + id,
        '<div class="kv"><span class="k">社团</span><span class="v">' + esc(report.teamId) + '</span>' +
        '<span class="k">周期</span><span class="v">' + esc(fmt(report.periodStart)) + ' ~ ' + esc(fmt(report.periodEnd)) + '</span>' +
        '<span class="k">快照摘要</span><span class="v">' + esc(report.summaryJson || '-') + '</span></div>' +
        '<h3 style="margin-top:16px">成员汇总</h3>' +
        pageTable(['班级', '姓名', '手机号', '应到', '实到', '缺勤', '迟到', '请假', '出勤率'], items, function (m) {
          return '<tr><td>' + esc(m.className || '-') + '</td><td>' + esc(m.nickName || '-') + '</td><td>' +
            esc(m.phone || '-') + '</td><td>' + esc(m.shouldAttend) + '</td><td>' + esc(m.attended) +
            '</td><td>' + esc(m.absent) + '</td><td>' + esc(m.late) + '</td><td>' + esc(m.leave) +
            '</td><td>' + esc(m.rate) + '%</td></tr>';
        }, '暂无明细') + sessionHtml,
        function () { return true; }, '关闭');

      // v1.12：页面能看到的逐人签到明细也能原样导出（同口径，含缺勤推导）
      var sessionExportBtn = $('#session-export');
      if (sessionExportBtn) {
        sessionExportBtn.onclick = function () {
          var url = buildUrl('/api/report/session-details/export', {
            teamId: report.teamId,
            from: ymd(new Date(report.periodStart), true),
            to: ymd(new Date(report.periodEnd), true)
          });
          fetch(url, { headers: { token: state.token } })
            .then(function (r) { if (!r.ok) throw new Error('导出失败'); return r.blob(); })
            .then(function (blob) {
              saveBlob(blob, '签到明细-' + fmt(report.periodStart).slice(0, 10) + '_' +
                fmt(report.periodEnd).slice(0, 10) + '.csv');
              toast('已导出签到明细');
            })
            .catch(function (e) { toast(e.message, 'err'); });
        };
      }
    }

    function roleLabel(role) {
      var code = Number(role);
      if (code === 2) return '社长';
      if (code === 3) return '老师';
      return '成员';
    }

    /* ---------------- v1.11 报表落地增强 ---------------- */

    // 最近一次查询结果，导出时直接复用，避免重复请求
    var profileCache = null;
    var warnCache = null;

    $('#profile-search').onclick = async function () {
      var box = $('#profile-box');
      var keyword = $('#profile-keyword').value.trim();
      if (!keyword) { toast('请输入姓名 / 手机号 / 班级', 'err'); return; }
      $('#profile-export').disabled = true;
      box.innerHTML = '<div class="loading">正在查询...</div>';
      try {
        var data = await request('/api/report/person-profile', {
          query: {
            keyword: keyword,
            from: $('#profile-from').value,
            to: $('#profile-to').value
          }
        });
        var persons = data.persons || [];
        var records = data.records || [];
        var summary = data.summary || {};
        if (!persons.length) {
          profileCache = null;
          box.innerHTML = '<div class="empty">没有匹配到「' + esc(keyword) + '」的人员</div>';
          return;
        }
        profileCache = { keyword: keyword, persons: persons, records: records, summary: summary };
        var personHtml = '<div class="hint">匹配到 ' + persons.length + ' 人：' +
          persons.slice(0, 20).map(function (p) {
            return esc(p.nickName || '-') + '（' + esc(p.className || '-') + '）';
          }).join('、') + (persons.length > 20 ? ' 等' : '') + '</div>';
        var summaryHtml = records.length
          ? '<div class="hint">区间统计：应到 ' + esc(summary.shouldAttend) + ' · 实到 ' + esc(summary.attended) +
            ' · 迟到 ' + esc(summary.late) + ' · 缺勤 ' + esc(summary.absent) + ' · 请假 ' + esc(summary.leave) +
            ' · 出勤率 ' + esc(summary.rate) + '%</div>'
          : '';
        box.innerHTML = personHtml + summaryHtml +
          pageTable(['场次时间', '社团', '场次名称', '班级', '姓名', '出勤状态', '签到时间', '签到方式'],
            records, function (r) {
              var cls = Number(r.status) === 3 ? ' class="row-bad"' :
                (Number(r.status) === 4 ? ' class="row-warn"' : '');
              return '<tr' + cls + '><td>' + esc(r.startTime || '-') + '</td><td>' + esc(r.teamName || '-') +
                '</td><td>' + esc(r.sessionTitle || '-') + '</td><td>' + esc(r.className || '-') + '</td><td>' +
                esc(r.nickName || '-') + '</td><td>' + esc(r.statusText || '-') + '</td><td>' +
                esc(r.checkinTime || '-') + '</td><td>' + esc(r.methodText || '-') + '</td></tr>';
            }, '该区间内此人没有考勤场次');
        $('#profile-export').disabled = records.length === 0;
      } catch (e) {
        box.innerHTML = '<div class="empty">' + esc(e.message) + '</div>';
      }
    };

    $('#profile-keyword').onkeydown = function (e) {
      if (e.key === 'Enter') $('#profile-search').click();
    };

    $('#profile-export').onclick = function () {
      if (!profileCache || !profileCache.records.length) return;
      var head = ['场次时间', '社团', '场次名称', '班级', '姓名', '手机号', '出勤状态', '签到时间', '签到方式'];
      var rows = [head].concat(profileCache.records.map(function (r) {
        return [r.startTime, r.teamName, r.sessionTitle, r.className, r.nickName, r.phone,
          r.statusText, r.checkinTime, r.methodText];
      }));
      saveCsv(rows, '个人考勤档案-' + profileCache.keyword + '-' + ymd(new Date(), false));
      toast('已导出 ' + profileCache.records.length + ' 条记录');
    };

    $('#warn-search').onclick = async function () {
      var box = $('#warn-box');
      var teamId = $('#warn-team').value;
      if (!teamId) { toast('请先选择社团', 'err'); return; }
      $('#warn-export').disabled = true;
      box.innerHTML = '<div class="loading">正在统计...</div>';
      try {
        var rows = await request('/api/report/absence-warning', {
          query: {
            teamId: teamId,
            from: $('#warn-from').value,
            to: $('#warn-to').value,
            minStreak: $('#warn-streak').value || 3
          }
        }) || [];
        var teamName = $('#warn-team').selectedOptions[0]
          ? $('#warn-team').selectedOptions[0].textContent : teamId;
        warnCache = { teamName: teamName, rows: rows };
        if (!rows.length) {
          box.innerHTML = '<div class="hint">该区间内没有成员连续缺勤达到阈值，状态良好</div>';
          return;
        }
        box.innerHTML = '<div class="hint">「' + esc(teamName) + '」共 ' + rows.length +
          ' 人达到连续缺勤阈值，建议优先联系名单靠前的人</div>' +
          pageTable(['班级', '姓名', '手机号', '角色', '连续缺勤场次', '最近一次出勤', '区间总场次'],
            rows, function (r) {
              return '<tr class="row-bad"><td>' + esc(r.className || '-') + '</td><td>' +
                esc(r.nickName || '-') + '</td><td>' + esc(r.phone || '-') + '</td><td>' +
                esc(roleLabel(r.role)) + '</td><td>' + esc(r.streak) + '</td><td>' +
                esc(r.lastAttend || '从未出勤') + '</td><td>' + esc(r.totalSessions) + '</td></tr>';
            }, '暂无预警');
        $('#warn-export').disabled = false;
      } catch (e) {
        box.innerHTML = '<div class="empty">' + esc(e.message) + '</div>';
      }
    };

    $('#warn-export').onclick = function () {
      if (!warnCache || !warnCache.rows.length) return;
      var head = ['社团', '班级', '姓名', '手机号', '角色', '连续缺勤场次', '最近一次出勤', '区间总场次'];
      var rows = [head].concat(warnCache.rows.map(function (r) {
        return [warnCache.teamName, r.className, r.nickName, r.phone, roleLabel(r.role),
          r.streak, r.lastAttend || '从未出勤', r.totalSessions];
      }));
      saveCsv(rows, '缺勤预警-' + warnCache.teamName + '-' + ymd(new Date(), false));
      toast('已导出 ' + warnCache.rows.length + ' 条预警');
    };

    loadReports();
  }

  /* ---------------- 教师管理 ---------------- */

  async function pageTeachers(main) {
    main.innerHTML = head('教师管理', '教师账号（指导教师）与社团绑定',
      '<button class="primary" id="teacher-add">新增教师</button>') +
      '<div class="card"><div class="toolbar">' +
        '<label class="field"><span>关键字</span><input id="teacher-name" maxlength="100" placeholder="姓名 / 账号 / 手机号"></label>' +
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
            // v1.10：先拉该教师已绑定的社团再打开勾选弹窗，
            // 原来直接开单下拉且不回显，所以不管绑过谁都会跳回列表第一个社团。
            btn.disabled = true;
            request('/api/teacher/' + id + '/teams')
              .then(function (bound) {
                var checked = (bound || []).map(function (b) { return b.teamId; });
                openTeamPicker('绑定指导教师 · ' + ((row && (row.nickname || row.username)) || id),
                  teams, checked, async function (teamIds) {
                    await request('/api/teacher/' + id + '/bind-teams', {
                      method: 'PUT', body: { teamIds: teamIds }
                    });
                    toast(teamIds.length ? ('已绑定 ' + teamIds.length + ' 个社团') : '已解除全部绑定');
                    load();
                  });
              })
              .catch(function (e) { toast(e.message || '读取已绑定社团失败', 'err'); })
              .then(function () { btn.disabled = false; });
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

  /* ---------------- 社长管理（v1.10） ---------------- */

  /**
   * 社长管理：所有 role=2 的学生在这里集中展示。
   *
   * <p>管理员可以任命（从花名册选人）、改联系方式、免职；
   * 社长本人在手机端通过 /api/president/me 改自己的电话，两边写的是同一份数据。
   */
  async function pagePresidents(main) {
    main.innerHTML = head('社长管理', '社长由花名册学生担任，一人可担任多个社团的社长；管理员可任命、改联系方式、免职',
      '<button class="primary" id="pres-add">任命社长</button>') +
      '<div class="card"><div class="toolbar">' +
        '<label class="field"><span>关键字</span><input id="pres-key" maxlength="100" placeholder="姓名 / 账号 / 手机号 / 社团"></label>' +
        '<label class="field"><span>社团</span><select id="pres-team"><option value="">全部社团</option></select></label>' +
        '<button id="pres-search">查询</button>' +
      '</div><div id="pres-table"><div class="loading">加载中...</div></div></div>';

    var teams = [];
    try { teams = await getTeams(); } catch (e) { /* 忽略 */ }
    $('#pres-team').innerHTML = '<option value="">全部社团</option>' + (teams || []).map(function (t) {
      return '<option value="' + esc(t.id) + '">' + esc(t.name) + '</option>';
    }).join('');

    var page = 1;
    var rows = [];

    async function load() {
      try {
        var data = await request('/api/president/list', {
          query: {
            keyword: $('#pres-key').value.trim(),
            teamId: $('#pres-team').value || '',
            page: page,
            size: 20
          }
        });
        rows = data.records || [];
        $('#pres-table').innerHTML = pageTable(
          ['姓名', '账号', '手机号', '班级', '担任社长的社团', '任职时间', '操作'], rows, function (r) {
            return '<tr><td>' + esc(r.name || '-') + '</td><td>' + esc(r.account || '-') + '</td><td>' +
              (r.phone ? esc(r.phone) : '<span class="badge warn">未填写</span>') + '</td><td>' +
              esc(r.className || '-') + '</td><td>' + esc(r.teamName || '-') + '</td><td>' +
              esc(fmt(r.joinTime)) + '</td><td class="actions">' +
              '<button class="small" data-act="phone" data-id="' + esc(r.memberId) + '">改电话</button>' +
              '<button class="small" data-act="move" data-id="' + esc(r.memberId) + '">换社团</button>' +
              '<button class="small danger" data-act="remove" data-id="' + esc(r.memberId) + '">免职</button>' +
              '</td></tr>';
          }, '还没有社长，点右上角「任命社长」从花名册里选人') +
          pager({ total: data.total, size: 20, current: page || 1 }, function (p) { page = p; load(); });

        $$('#pres-table [data-act]').forEach(function (btn) {
          var memberId = btn.getAttribute('data-id');
          var row = rows.find(function (r) { return String(r.memberId) === String(memberId); });
          var act = btn.getAttribute('data-act');
          if (act === 'phone') btn.onclick = function () { editPresidentPhone(row, load); };
          if (act === 'move') btn.onclick = function () { movePresidentTeam(row, teams, load); };
          if (act === 'remove') btn.onclick = function () { removePresident(row, load); };
        });
      } catch (e) {
        $('#pres-table').innerHTML = '<div class="empty">' + esc(e.message) + '</div>';
      }
    }

    /** 改联系方式：管理员手填，写 sys_user.phone，社长手机端看到的就是这里 */
    function editPresidentPhone(row, done) {
      openFormModal('修改社长联系方式 · ' + (row.name || ''), [
        { name: 'phone', label: '手机号（11 位，1 开头）', placeholder: '例如 13800001111' }
      ], { phone: row.phone || '' }, async function (payload) {
        var phone = (payload.phone || '').trim();
        if (phone && !/^1\d{10}$/.test(phone)) {
          toast('手机号应为 11 位、1 开头', 'err');
          return;
        }
        await request('/api/president/' + row.memberId, { method: 'PUT', body: { phone: phone } });
        toast('已保存');
        done();
      });
    }

    /** 换社团：把该社长搬到另一个社团（原社团置为普通成员，新社团设社长） */
    function movePresidentTeam(row, allTeams, done) {
      if (!allTeams || !allTeams.length) { toast('还没有社团', 'err'); return; }
      openFormModal('调整社长所在社团 · ' + (row.name || ''), [
        { name: 'teamId', label: '社团', type: 'select-number', required: true,
          options: allTeams.map(function (t) { return { value: t.id, label: t.name }; }) }
      ], { teamId: row.teamId }, async function (payload) {
        if (String(payload.teamId) === String(row.teamId)) { toast('社团没有变化'); return; }
        await request('/api/president', {
          method: 'POST',
          body: { userId: row.userId, teamId: payload.teamId }
        });
        await request('/api/president/' + row.memberId, { method: 'DELETE' });
        toast('已调整');
        done();
      });
    }

    /** 免职：role 退回 0，人仍留在社团里 */
    function removePresident(row, done) {
      confirmAction('确认免去「' + (row.name || '') + '」在「' + (row.teamName || '') + '」的社长身份？\n免职后该学生仍是社团普通成员。',
        async function () {
          await request('/api/president/' + row.memberId, { method: 'DELETE' });
          toast('已免职');
          done();
        });
    }

    /** 任命社长：先选社团，再按关键字从花名册里选学生 */
    function openAppointForm() {
      if (!teams || !teams.length) { toast('还没有社团，请先创建社团', 'err'); return; }
      var body =
        '<label class="field"><span>社团 *</span><select id="pa-team">' +
          teams.map(function (t) { return '<option value="' + esc(t.id) + '">' + esc(t.name) + '</option>'; }).join('') +
        '</select></label>' +
        '<label class="field"><span>找学生（姓名 / 学号 / 班级）</span>' +
          '<input id="pa-key" maxlength="100" placeholder="输入关键字后回车搜索" autocomplete="off"></label>' +
        '<div class="row-inline"><button class="small" id="pa-search">搜索花名册</button>' +
          '<span class="hint" id="pa-tip" style="margin:0"></span></div>' +
        '<label class="field"><span>花名册学生 *</span><select id="pa-roster" size="8"></select></label>' +
        '<label class="field"><span>联系方式（可留空，社长也可在手机端自己填）</span>' +
          '<input id="pa-phone" maxlength="20" placeholder="例如 13800001111"></label>' +
        '<div class="hint">任命后该学生自动获得社长权限（本社团的成员、考勤、审批、报表）；如果学生账号还没建，会自动建好。</div>';

      openModal('任命社长', body, async function (root) {
        var rosterId = $('#pa-roster', root).value;
        if (!rosterId) { toast('请先搜索并选中一个学生', 'err'); return false; }
        var phone = ($('#pa-phone', root).value || '').trim();
        if (phone && !/^1\d{10}$/.test(phone)) { toast('手机号应为 11 位、1 开头', 'err'); return false; }
        await request('/api/president', {
          method: 'POST',
          body: { rosterId: Number(rosterId), teamId: Number($('#pa-team', root).value), phone: phone }
        });
        toast('已任命');
        page = 1;
        load();
        return true;
      }, '任命');

      async function searchCandidates() {
        var tip = $('#pa-tip');
        var select = $('#pa-roster');
        if (!tip || !select) return;
        tip.textContent = '搜索中…';
        try {
          var data = await request('/api/roster/list', {
            query: { currentPage: 1, pageSize: 50, keyword: $('#pa-key').value.trim(), status: 1 }
          });
          var list = data.records || [];
          select.innerHTML = list.length
            ? list.map(function (r) {
                return '<option value="' + esc(r.id) + '">' + esc(r.realName) + ' · ' +
                  esc(r.className || '-') + ' · ' + esc(r.semester || '') + '</option>';
              }).join('')
            : '<option value="">没有匹配的学生</option>';
          tip.textContent = '共 ' + list.length + ' 人（最多显示 50 人，可用关键字缩小范围）';
        } catch (e) {
          tip.textContent = '搜索失败：' + e.message;
        }
      }

      $('#pa-search').onclick = searchCandidates;
      $('#pa-key').addEventListener('keydown', function (e) {
        if (e.key === 'Enter') { e.preventDefault(); searchCandidates(); }
      });
      searchCandidates();
    }

    $('#pres-search').onclick = function () { page = 1; load(); };
    $('#pres-key').addEventListener('keydown', function (e) {
      if (e.key === 'Enter') { e.preventDefault(); page = 1; load(); }
    });
    $('#pres-team').onchange = function () { page = 1; load(); };
    $('#pres-add').onclick = openAppointForm;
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
          btn.onclick = function () {
            withBusy(btn, async function () {
              try {
                await request('/api/notification/' + btn.getAttribute('data-id') + '/read', { method: 'PUT' });
                toast('已标为已读');
                load();
              } catch (e) { toast(e.message, 'err'); }
            });
          };
        });
      } catch (e) { $('#notify-list').innerHTML = '<div class="empty">' + esc(e.message) + '</div>'; }
    }

    $('#notify-read-all').onclick = function () {
      withBusy(this, async function () {
        try { await request('/api/notification/read-all', { method: 'PUT' }); toast('已全部标为已读'); load(); }
        catch (e) { toast(e.message, 'err'); }
      });
    };
    load();
  }

  /* ---------------- 系统配置 ---------------- */

  var CFG_WEEK_NAMES = ['周一', '周二', '周三', '周四', '周五', '周六', '周日'];

  /**
   * 系统配置页：后端下发「分组 + 中文标签 + 控件类型 + 默认值」，这里直接渲染成
   * 开关 / 下拉 / 数字 / 文本框，用户不用再面对 cfg_key 键值对；
   * 报表周期单独用图形化卡片，界面上不出现 cron 表达式。
   */
  async function pageConfig(main) {
    main.innerHTML = head('系统配置', '分组图形化设置，改完点「保存」立即生效',
      '<button class="small" id="config-refresh">刷新</button>') +
      '<div id="config-groups"><div class="card"><div class="loading">加载中...</div></div></div>' +
      '<div class="card" id="report-card"><h3>报表自动生成</h3><div class="loading">加载中...</div></div>' +
      '<div id="config-unknown"></div>';

    $('#config-refresh').onclick = function () { pageConfig($('#main')); };

    try {
      var schema = await request('/api/config/schema');
      renderConfigGroups(schema || {});
    } catch (e) {
      $('#config-groups').innerHTML = '<div class="card"><div class="empty">' + esc(e.message) + '</div></div>';
    }

    loadReportCard();
  }

  /** 按控件类型渲染单个配置项的输入控件 */
  function cfgControlHtml(item) {
    var key = esc(item.key);
    var value = item.value === undefined || item.value === null ? '' : String(item.value);
    var ph = ' placeholder="' + esc(item.placeholder || '') + '"';
    if (item.type === 'switch') {
      return '<label class="switch"><input type="checkbox" data-cfg="' + key + '"' +
        (value === 'true' ? ' checked' : '') + '><i></i></label>';
    }
    if (item.type === 'select') {
      return '<select data-cfg="' + key + '">' + (item.options || []).map(function (o) {
        return '<option value="' + esc(o.value) + '"' + (String(o.value) === value ? ' selected' : '') +
          '>' + esc(o.label) + '</option>';
      }).join('') + '</select>';
    }
    if (item.type === 'number') {
      return '<input type="number" data-cfg="' + key + '" value="' + esc(value) + '"' +
        (item.min === null || item.min === undefined ? '' : ' min="' + esc(item.min) + '"') +
        (item.max === null || item.max === undefined ? '' : ' max="' + esc(item.max) + '"') + ph + '>';
    }
    if (item.type === 'textarea') {
      return '<textarea data-cfg="' + key + '"' + ph + '>' + esc(value) + '</textarea>';
    }
    return '<input type="text" data-cfg="' + key + '" value="' + esc(value) + '"' + ph + '>';
  }

  /** 渲染分组卡片 + 未归类项 */
  function renderConfigGroups(schema) {
    var groups = schema.groups || [];
    $('#config-groups').innerHTML = groups.map(function (group) {
      var rows = (group.items || []).map(function (item) {
        return '<div class="cfg-item">' +
          '<div class="cfg-label">' + esc(item.label) +
          (item.changed ? '<span class="badge info cfg-changed">已改过</span>' : '') + '</div>' +
          '<div class="cfg-ctrl">' + cfgControlHtml(item) + '</div>' +
          (item.hint ? '<div class="cfg-hint">' + esc(item.hint) + '</div>' : '') +
          '</div>';
      }).join('');
      return '<div class="card cfg-card">' +
        '<h3>' + esc(group.name) + '</h3>' +
        (group.description ? '<div class="hint inline">' + esc(group.description) + '</div>' : '') +
        '<div class="cfg-list">' + rows + '</div>' +
        '<div class="row-inline">' +
        '<button class="primary" data-save-group="' + esc(group.key) + '">保存「' + esc(group.name) + '」</button>' +
        '<button class="small" data-reset-group="' + esc(group.key) + '">恢复本组默认</button>' +
        '</div></div>';
    }).join('') || '<div class="card"><div class="empty">暂无可配置项</div></div>';

    $$('#config-groups [data-save-group]').forEach(function (btn) {
      btn.onclick = function () { saveConfigGroup(btn); };
    });
    $$('#config-groups [data-reset-group]').forEach(function (btn) {
      btn.onclick = function () { resetConfigGroup(btn); };
    });

    var unknown = schema.unknown || [];
    if (!unknown.length) {
      $('#config-unknown').innerHTML = '';
      return;
    }
    $('#config-unknown').innerHTML = '<div class="card cfg-card"><h3>其它配置</h3>' +
      '<div class="hint inline">这些是数据库里已有、但还没归入上面分组的配置项。这里同样可以直接修改，保证任何配置都找得到编辑入口。</div>' +
      '<div class="cfg-list">' + unknown.map(function (u) {
        return '<div class="cfg-item"><div class="cfg-label">' + esc(u.key) +
          (u.remark ? '<span class="cfg-note">' + esc(u.remark) + '</span>' : '') + '</div>' +
          '<div class="cfg-ctrl"><input type="text" data-cfg="' + esc(u.key) + '" value="' + esc(u.value) + '"></div>' +
          '</div>';
      }).join('') + '</div>' +
      '<div class="row-inline"><button class="primary" id="config-save-unknown">保存其它配置</button></div></div>';
    $('#config-save-unknown').onclick = function () { saveConfigGroup(this, '#config-unknown'); };
  }

  /** 保存某个卡片内所有配置项 */
  async function saveConfigGroup(btn, scopeSelector) {
    var card = scopeSelector ? $(scopeSelector) : btn.closest('.cfg-card');
    var values = {};
    $$('[data-cfg]', card).forEach(function (el) {
      var key = el.getAttribute('data-cfg');
      values[key] = el.type === 'checkbox' ? (el.checked ? 'true' : 'false') : el.value;
    });
    if (!Object.keys(values).length) {
      toast('没有需要保存的配置', 'err');
      return;
    }
    withBusy(btn, async function () {
      try {
        await request('/api/config', { method: 'PUT', body: { configs: values } });
        toast('已保存');
      } catch (e) {
        toast(e.message, 'err');
      }
    });
  }

  /** 恢复本组默认值 */
  function resetConfigGroup(btn) {
    var card = btn.closest('.cfg-card');
    var keys = $$('[data-cfg]', card).map(function (el) { return el.getAttribute('data-cfg'); });
    confirmAction('恢复这一组的默认设置？当前填写的值会被覆盖。', async function () {
      await request('/api/config/reset', { method: 'POST', body: { keys: keys } });
      toast('已恢复默认');
      pageConfig($('#main'));
    });
  }

  /** 生成 时 / 分 下拉 */
  function cfgTimeOptions(selected, max) {
    var out = '';
    for (var i = 0; i <= max; i++) {
      out += '<option value="' + i + '"' + (i === Number(selected) ? ' selected' : '') + '>' +
        (i < 10 ? '0' + i : i) + '</option>';
    }
    return out;
  }

  async function loadReportCard() {
    try {
      var schedule = await request('/api/config/report-schedule');
      renderReportCard(schedule || {});
    } catch (e) {
      var box = $('#report-card');
      if (box) box.innerHTML = '<h3>报表自动生成</h3><div class="empty">' + esc(e.message) + '</div>';
    }
  }

  /** 报表自动生成：全图形化，界面不出现 cron */
  function renderReportCard(s) {
    var enabled = !!s.enabled;
    var freq = s.frequency || 'daily';
    var dow = Number(s.dayOfWeek) || 1;
    var dom = Number(s.dayOfMonth) || 1;
    var hour = s.hour === undefined || s.hour === null ? 2 : Number(s.hour);
    var minute = s.minute === undefined || s.minute === null ? 0 : Number(s.minute);
    var nextRuns = s.nextRuns || [];

    var domOptions = '';
    for (var d = 1; d <= 28; d++) {
      domOptions += '<option value="' + d + '"' + (d === dom ? ' selected' : '') + '>' + d + ' 日</option>';
    }

    $('#report-card').innerHTML = '<h3>报表自动生成</h3>' +
      '<div class="cfg-list">' +
        '<div class="cfg-item"><div class="cfg-label">自动生成</div><div class="cfg-ctrl">' +
          '<label class="switch"><input type="checkbox" id="rep-enabled"' + (enabled ? ' checked' : '') + '><i></i></label>' +
        '</div><div class="cfg-hint">关闭后不再按时间自动生成，仍可点「立即生成一次」补报表。</div></div>' +

        '<div class="cfg-item"><div class="cfg-label">多久生成一次</div><div class="cfg-ctrl">' +
          '<select id="rep-frequency">' +
          [['daily', '每天'], ['weekly', '每周'], ['monthly', '每月']].map(function (o) {
            return '<option value="' + o[0] + '"' + (freq === o[0] ? ' selected' : '') + '>' + o[1] + '</option>';
          }).join('') + '</select></div></div>' +

        '<div class="cfg-item" id="rep-dow-wrap"' + (freq === 'weekly' ? '' : ' style="display:none"') + '>' +
          '<div class="cfg-label">星期几</div><div class="cfg-ctrl"><select id="rep-dow">' +
          CFG_WEEK_NAMES.map(function (n, i) {
            return '<option value="' + (i + 1) + '"' + (dow === i + 1 ? ' selected' : '') + '>' + n + '</option>';
          }).join('') + '</select></div></div>' +

        '<div class="cfg-item" id="rep-dom-wrap"' + (freq === 'monthly' ? '' : ' style="display:none"') + '>' +
          '<div class="cfg-label">每月几号</div><div class="cfg-ctrl"><select id="rep-dom">' + domOptions + '</select></div>' +
          '<div class="cfg-hint">只能选 1~28 号，避免 2 月没有 29~31 号导致当月漏生成。</div></div>' +

        '<div class="cfg-item"><div class="cfg-label">几点生成</div><div class="cfg-ctrl cfg-time">' +
          '<select id="rep-hour">' + cfgTimeOptions(hour, 23) + '</select><span>时</span>' +
          '<select id="rep-minute">' + cfgTimeOptions(minute, 59) + '</select><span>分</span>' +
        '</div><div class="cfg-hint">按服务器时间（北京时间 GMT+8）执行。</div></div>' +
      '</div>' +

      '<div class="hint inline">当前设置：<strong>' + esc(s.description || '每天 02:00') + '</strong> 自动生成，统计范围是<strong>' +
      esc(s.periodText || '前一天') + '</strong>。' +
      (s.simple === false ? ' 现有设置比较特殊，重新选一次「多久生成一次 + 时间」即可改成上面这种形式。' : '') + '</div>' +

      (nextRuns.length
        ? '<div class="kv cfg-next"><span class="k">下次生成</span><span class="v">' +
          nextRuns.map(function (r) { return esc(r.time) + '（' + esc(r.text) + '）'; }).join('<br>') + '</span>' +
          '<span class="k">上次统计范围</span><span class="v">' +
          esc((s.lastPeriod && s.lastPeriod.from) || '-') + ' ~ ' + esc((s.lastPeriod && s.lastPeriod.to) || '-') +
          '</span></div>'
        : '') +

      '<div class="row-inline">' +
        '<button class="primary" id="rep-save">保存设置</button>' +
        '<button id="rep-run-now">立即生成一次</button>' +
        '<button class="small" id="rep-goto">去查看报表</button>' +
      '</div><div id="rep-run-result"></div>';

    $('#rep-frequency').onchange = function () {
      $('#rep-dow-wrap').style.display = this.value === 'weekly' ? '' : 'none';
      $('#rep-dom-wrap').style.display = this.value === 'monthly' ? '' : 'none';
    };

    $('#rep-save').onclick = async function () {
      var btn = this;
      btn.disabled = true;
      try {
        await request('/api/config/report-schedule', {
          method: 'PUT',
          body: {
            enabled: $('#rep-enabled').checked,
            frequency: $('#rep-frequency').value,
            dayOfWeek: Number($('#rep-dow').value),
            dayOfMonth: Number($('#rep-dom').value),
            hour: Number($('#rep-hour').value),
            minute: Number($('#rep-minute').value)
          }
        });
        toast('报表设置已保存');
        loadReportCard();
      } catch (e) {
        toast(e.message, 'err');
      } finally {
        btn.disabled = false;
      }
    };

    $('#rep-run-now').onclick = async function () {
      var btn = this;
      btn.disabled = true;
      btn.textContent = '生成中…';
      try {
        var result = await request('/api/config/report-schedule/run-now', { method: 'POST' });
        $('#rep-run-result').innerHTML = '<div class="hint inline">已按「' + esc(result.periodText) +
          '」（' + esc(result.from) + ' ~ ' + esc(result.to) + '）生成 <strong>' + esc(result.generated) +
          '</strong> 份报表。</div>';
        toast('已生成 ' + result.generated + ' 份报表');
      } catch (e) {
        $('#rep-run-result').innerHTML = '<div class="hint inline">' + esc(e.message) + '</div>';
      } finally {
        btn.disabled = false;
        btn.textContent = '立即生成一次';
      }
    };

    $('#rep-goto').onclick = function () { location.hash = '#/reports'; };
  }

  /* ---------------- 操作日志 / 管理员 / 连接设置 ---------------- */

  async function pageAudit(main) {
    main.innerHTML = head('操作日志', '写操作全量记录，读操作仅在失败时记录；含业务结果与失败原因',
      '<button class="small" id="audit-refresh">刷新</button>' +
      '<button class="small" id="audit-download">下载诊断包</button>') +
      '<div class="card">' +
        '<div class="toolbar toolbar-wrap">' +
          '<label class="field"><span>关键字</span><input id="audit-keyword" maxlength="100" placeholder="账号 / 路径 / 动作 / 失败原因"></label>' +
          '<label class="field"><span>方法</span><select id="audit-method">' +
            '<option value="">全部</option><option>GET</option><option>POST</option><option>PUT</option><option>DELETE</option>' +
          '</select></label>' +
          '<label class="field"><span>结果</span><select id="audit-result">' +
            '<option value="">全部</option><option value="fail">失败</option><option value="success">成功</option>' +
          '</select></label>' +
          '<button id="audit-search">查询</button>' +
        '</div>' +
        '<div id="audit-table"><div class="loading">加载中...</div></div>' +
        '<div id="audit-pager"></div>' +
      '</div>' +
      '<div class="card">' +
        '<div class="toolbar toolbar-wrap"><h3>服务器运行日志（最近 200 行）</h3><span class="spacer"></span>' +
          '<button class="small" id="audit-log-refresh">刷新日志</button>' +
        '</div>' +
        '<div id="audit-log-meta" class="hint"></div>' +
        '<pre class="log-view" id="audit-log-view">加载中...</pre>' +
      '</div>';

    var page = 1;
    var pageSize = 100;

    function resultCell(r) {
      var code = (r.bizCode === null || r.bizCode === undefined) ? (r.status || '-') : r.bizCode;
      var failed = Number(code) !== 200 || Number(r.status || 200) >= 400;
      var extra = '';
      if (r.resultMsg) extra += ' ' + r.resultMsg;
      if (r.errorDetail) extra += '（' + r.errorDetail + '）';
      var title = [r.resultMsg, r.errorDetail].filter(Boolean).join(' | ');
      return '<span class="badge ' + (failed ? 'bad' : 'good') + '"' + titleAttr(title) + '>' +
        (failed ? '失败' : '成功') + ' ' + esc(code) + '</span>' +
        (extra ? '<div class="hint">' + esc(extra.trim()) + '</div>' : '');
    }

    function renderRows(data) {
      var rows = data.records || [];
      $('#audit-table').innerHTML = pageTable(
        ['ID', '时间', '操作人', '操作', '请求', '结果', '耗时', 'IP / 客户端'], rows, function (r) {
          var req = '<div>' + esc(r.method) + ' ' + esc(r.path || '-') + '</div>' +
            (r.queryString ? '<div class="hint">?' + esc(r.queryString) + '</div>' : '');
          var dur = (r.durationMs === null || r.durationMs === undefined) ? '-' : esc(r.durationMs) + 'ms';
          var net = '<div>' + esc(r.ip || '-') + '</div>' +
            (r.clientInfo ? '<div class="hint">' + esc(r.clientInfo) + '</div>' : '');
          return '<tr><td>' + esc(r.id) + '</td><td>' + esc(fmt(r.createTime)) + '</td><td>' +
            esc(r.username || r.userId || '-') + '</td><td>' + esc(r.action || '-') + '</td><td>' + req +
            '</td><td>' + resultCell(r) + '</td><td>' + dur + '</td><td>' + net + '</td></tr>';
        }, '暂无操作记录');
      var pagerBox = $('#audit-pager');
      if (!pagerBox) return;
      pagerBox.innerHTML = data.total > pageSize
        ? pager(data, function (next) { page = next; loadList(); })
        : '';
    }

    async function loadList() {
      var box = $('#audit-table');
      if (!box) return;
      box.innerHTML = '<div class="loading">加载中...</div>';
      try {
        var data = await request('/api/audit/list', {
          query: {
            currentPage: page,
            pageSize: pageSize,
            keyword: $('#audit-keyword') ? $('#audit-keyword').value.trim() : '',
            method: $('#audit-method') ? $('#audit-method').value : '',
            result: $('#audit-result') ? $('#audit-result').value : ''
          }
        });
        renderRows(data || {});
      } catch (e) {
        box.innerHTML = '<div class="empty">' + esc(e.message) + '</div>';
        var pagerBox = $('#audit-pager');
        if (pagerBox) pagerBox.innerHTML = '';
      }
    }

    async function loadServerLogs() {
      var view = $('#audit-log-view');
      var meta = $('#audit-log-meta');
      if (!view) return;
      view.textContent = '加载中...';
      try {
        var data = await request('/api/audit/logs', { query: { lines: 200 } });
        if (!data.exists) {
          meta.textContent = '日志文件：' + (data.file || '-') + '（尚未生成）';
          view.textContent = '日志文件尚未生成，服务端产生日志后这里会自动出现。';
          return;
        }
        meta.textContent = '日志文件：' + data.file + ' · ' + Math.max(1, Math.ceil(num(data.size) / 1024)) + ' KB';
        var lines = data.lines || [];
        view.textContent = lines.length ? lines.join('\n') : '（日志文件为空）';
        view.scrollTop = view.scrollHeight;
      } catch (e) {
        meta.textContent = '';
        view.textContent = '加载日志失败：' + (e.message || e);
      }
    }

    async function downloadDiagnostic() {
      try {
        var response = await fetch(buildUrl('/api/audit/diagnostic'), { headers: { token: state.token } });
        if (!response.ok) throw new Error(httpErrorText(response.status));
        var type = response.headers.get('content-type') || '';
        if (type.indexOf('application/zip') < 0) {
          var json = await response.json();
          throw new Error(json.msg || '下载诊断包失败');
        }
        var blob = await response.blob();
        saveBlob(blob, '诊断包-' + ymd(new Date(), true).replace(/[: ]/g, '-') + '.zip');
        toast('诊断包已下载');
      } catch (e) {
        toast(e.message || '下载诊断包失败', 'err');
      }
    }

    $('#audit-search').onclick = function () { page = 1; loadList(); };
    $('#audit-keyword').onkeydown = function (e) {
      if (e.key === 'Enter') { page = 1; loadList(); }
    };
    $('#audit-refresh').onclick = function () { loadList(); loadServerLogs(); };
    $('#audit-log-refresh').onclick = loadServerLogs;
    $('#audit-download').onclick = downloadDiagnostic;
    loadList();
    loadServerLogs();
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
        $('#admin-table').innerHTML = pageTable(['ID', '用户名（即登录名）', '手机号', '权限', '状态', '操作'], rows || [], function (a) {
          return '<tr><td>' + esc(a.id || a.userId) + '</td><td>' + esc(a.username) +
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
      // v1.13：登录名就是用户名，同一个字段；不再让管理员填两遍名字。
      var baseFields = [
        { name: 'username', label: '用户名（即登录名）', required: !row,
          help: '管理员用它在 WebUI 登录；姓名不再单独填写，默认显示这个用户名' },
        { name: 'password', label: row ? '密码（留空表示不修改）' : '密码', type: 'password', required: !row },
        { name: 'phone', label: '手机号' },
        { name: 'status', label: '状态', type: 'select-number', options: [
          { value: '1', label: '启用' }, { value: '0', label: '禁用' }
        ] }
      ];
      var initial = row ? Object.assign({}, row, {
        realName: row.realName || row.nickname || '',
        status: String(row.status === undefined || row.status === null ? 1 : row.status)
      }) : { status: '1' };

      var headHtml = baseFields.map(function (f) { return fieldHtml(f, initial[f.name]); }).join('');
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
      }, '保存', function (root) {
        if (row) {
          var nameInput = $('#admin-form [name=username]', root);
          if (nameInput) {
            nameInput.disabled = true;
            nameInput.title = '用户名即登录名，创建后不可修改';
          }
        }
      });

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

  /** 备份 data 节点 → 模块 key 映射（兼容没有 modules 字段的历史备份） */
  var DATA_KEY_MODULE = {
    teams: 'teams', members: 'teams', archives: 'teams',
    sessions: 'attendance', records: 'attendance', leaves: 'attendance',
    reports: 'attendance', reportItems: 'attendance',
    news: 'content', signups: 'content', teamApplies: 'content',
    roster: 'roster', accounts: 'accounts', superAdmins: 'accounts',
    configs: 'config', auditLogs: 'audit'
  };

  /** 与后端 S-13 一致：每个模块在备份 data 中必须齐全的节点 */
  var MODULE_REQUIRED_KEYS = {
    teams: ['teams', 'members', 'archives'],
    attendance: ['sessions', 'records', 'leaves', 'reports', 'reportItems'],
    content: ['news', 'signups', 'teamApplies'],
    roster: ['roster'],
    accounts: ['accounts', 'superAdmins'],
    config: ['configs'],
    audit: ['auditLogs']
  };

  async function pageData(main) {
    // 导出与概览普通管理员可用；导入/重置只给超管
    var canDanger = isSuper();
    main.innerHTML = head('数据管理', '按模块导出、导入、重置；超管账号在任何操作下都会保留',
      '<button id="data-export">导出所选</button>') +
      (canDanger ? '' : '<div class="hint"><b>权限说明：</b>普通管理员仅可查看数据概览与导出备份；' +
        '「导入备份」「重置所选模块」与「孤儿数据清理」属于高危操作，仅超级管理员可执行。' +
        '如需导入或重置数据，请联系超级管理员。</div>') +
      '<div class="card"><h3>当前数据概览</h3><div id="data-overview"><div class="loading">加载中...</div></div></div>' +
      (canDanger
        ? '<div class="card"><h3>孤儿数据体检</h3>' +
            '<div class="hint">花名册里已经没有这个人，但学生账号、社团成员、签到记录还留着——这就是「重置完发现人还在」的原因。' +
            '下面自动比对，可以一键清掉，也可只体检不动数据。</div>' +
            '<div id="orphan-box"><div class="loading">正在体检...</div></div>' +
            '<div class="toolbar" style="margin-top:10px">' +
              '<button class="small" id="orphan-check">重新体检</button>' +
              '<button class="small danger" id="orphan-purge" disabled>一键清理孤儿数据</button>' +
            '</div>' +
          '</div>'
        : '') +
      '<div class="card"><h3>选择数据模块</h3>' +
        '<div id="data-modules"><div class="loading">加载中...</div></div>' +
        '<div class="row-inline" style="margin-top:10px">' +
          '<button class="small" id="mod-all">全选</button>' +
          '<button class="small" id="mod-none">全不选</button>' +
          '<span class="spacer"></span><span class="hint inline" id="mod-hint">勾选本次要' +
            (canDanger ? '导出 / 导入 / 重置' : '导出') + '的数据范围</span>' +
        '</div>' +
        '<div class="hint">「账号与权限」只覆盖管理员与教师账号，学生账号由花名册派生、不受影响；' +
        '<b>超管账号（含密码与全部权限）在任何导出、导入、重置中都会自动保留。</b></div>' +
      '</div>' +
      (canDanger
        ? '<div class="grid cols-2">' +
            '<div class="card"><h3>导入备份</h3>' +
              '<div class="hint">选择此前本系统导出的 JSON 备份，按上方勾选的模块覆盖导入。' +
              '导入前会显示备份的来源与条数，确认后才执行。</div>' +
              '<label class="field"><span>备份文件（.json）</span><input id="data-file" type="file" accept=".json,application/json"></label>' +
              '<button id="data-import" class="danger">导入并覆盖所选模块</button>' +
            '</div>' +
            '<div class="card"><h3>重置所选模块</h3>' +
              '<div class="danger-box">重置会清空上方勾选模块的全部数据，操作不可撤销。<br>' +
              '如需保留现状，请先「导出所选」。超管账号不会被删除。</div>' +
              '<button id="data-reset" class="danger">重置所选模块</button>' +
            '</div>' +
          '</div>'
        : '<div class="card"><div class="hint">导入与重置为高危操作，仅超级管理员可执行。如需重置，请联系超管。</div></div>');

    var modules = [];

    async function loadModules() {
      try {
        modules = await request('/api/webui/data-modules') || [];
        $('#data-modules').innerHTML = modules.map(function (m) {
          return '<label class="data-module">' +
            '<input type="checkbox" data-mod="' + esc(m.key) + '" checked>' +
            '<span class="dm-main"><span class="dm-name">' + esc(m.name) + '</span>' +
            '<span class="dm-desc">' + esc(m.description) + '</span></span>' +
            '<span class="dm-count">' + num(m.count) + ' 条</span></label>';
        }).join('') || '<div class="empty">暂无可管理的数据模块</div>';
        syncHint();
      } catch (e) {
        $('#data-modules').innerHTML = '<div class="empty">' + esc(e.message) + '</div>';
      }
    }

    function selectedModules() {
      return $$('#data-modules input[data-mod]:checked').map(function (box) {
        return box.getAttribute('data-mod');
      });
    }

    function moduleName(key) {
      var hit = modules.find(function (m) { return m.key === key; });
      return hit ? hit.name : key;
    }

    function moduleNames(keys) {
      return keys.map(moduleName).join('、') || '（未选择）';
    }

    function syncHint() {
      var keys = selectedModules();
      var hint = $('#mod-hint');
      if (hint) hint.textContent = '已选 ' + keys.length + ' 个模块：' + moduleNames(keys);
    }

    async function loadOverview() {
      try {
        var data = await request('/api/webui/data-overview');
        var items = [
          ['社团', data.teams], ['成员', data.members], ['新闻活动', data.news],
          ['报名', data.signups], ['考勤场次', data.sessions], ['签到记录', data.records],
          ['请假', data.leaves], ['报表快照', data.reports], ['花名册', data.roster],
          ['已删除社团归档', data.archives], ['管理员/教师账号', data.accounts],
          ['系统配置', data.configs], ['操作日志', data.auditLogs]
        ];
        var supers = data.superAdmins || [];
        $('#data-overview').innerHTML = '<div class="grid cols-3">' + items.map(function (it) {
          return '<div class="stat"><div class="label">' + esc(it[0]) + '</div><div class="value">' +
            num(it[1]) + '</div></div>';
        }).join('') + '</div>' +
          '<div class="hint">受保护的超管账号：<b>' + (supers.length ? esc(supers.join('、')) : '（无，将自动提升一个管理员）') +
          '</b>，不受任何重置/导入影响。</div>';
      } catch (e) {
        $('#data-overview').innerHTML = '<div class="empty">' + esc(e.message) + '</div>';
      }
    }

    $('#data-export').onclick = function () {
      var keys = selectedModules();
      if (!keys.length) { toast('请先勾选至少一个数据模块', 'err'); return; }
      withBusy(this, async function () {
        try {
          var data = await request('/api/webui/data-export', { query: { modules: keys.join(',') } });
          var blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
          var a = document.createElement('a');
          a.href = URL.createObjectURL(blob);
          a.download = '社团数据备份-' + ymd(new Date(), false) + '-(' + keys.join('+') + ').json';
          a.click();
          setTimeout(function () { URL.revokeObjectURL(a.href); }, 60000);
          toast('已导出 ' + keys.length + ' 个模块');
        } catch (e) { toast(e.message, 'err'); }
      });
    };

    var modAll = $('#mod-all');
    var modNone = $('#mod-none');
    if (modAll) modAll.onclick = function () {
      $$('#data-modules input[data-mod]').forEach(function (b) { b.checked = true; });
      syncHint();
    };
    if (modNone) modNone.onclick = function () {
      $$('#data-modules input[data-mod]').forEach(function (b) { b.checked = false; });
      syncHint();
    };

    /* v1.11 孤儿数据体检：花名册已删但学生账号/成员/签到还留着 */
    var orphanState = null;

    async function checkOrphans() {
      var box = $('#orphan-box');
      if (!box) return;
      box.innerHTML = '<div class="loading">正在体检...</div>';
      try {
        var data = await request('/api/roster/orphan-check');
        orphanState = data || {};
        var items = [
          ['学生账号', data.orphanAccounts, '花名册已不存在，账号仍能登录'],
          ['社团成员', data.orphanMembers, '人已不在花名册，仍挂在社团里'],
          ['签到记录', data.orphanRecords, '人已不在花名册，考勤还在统计'],
          ['空班级', data.orphanClasses, '班级名单里没人且没有花名册']
        ];
        box.innerHTML = '<div class="grid cols-4">' + items.map(function (it) {
          var value = num(it[1]);
          return '<div class="stat"><div class="label">' + esc(it[0]) + '</div>' +
            '<div class="value"' + (value > 0 ? ' style="color:#e04a4a"' : '') + '>' + value + '</div>' +
            '<div class="hint" style="margin:4px 0 0;font-size:12px">' + esc(it[2]) + '</div></div>';
        }).join('') + '</div>' +
          '<div class="hint">' + (data.hasOrphan
            ? '检测到孤儿数据，建议点下方「一键清理」——不会动任何在册学生的数据。'
            : '没有孤儿数据，花名册、学生账号、社团成员、签到记录是一致的。') + '</div>';
        var purgeBtn = $('#orphan-purge');
        if (purgeBtn) purgeBtn.disabled = !data.hasOrphan;
      } catch (e) {
        box.innerHTML = '<div class="empty">' + esc(e.message) + '</div>';
      }
    }

    var orphanRecheck = $('#orphan-check');
    if (orphanRecheck) orphanRecheck.onclick = checkOrphans;
    var orphanPurge = $('#orphan-purge');
    if (orphanPurge) orphanPurge.onclick = function () {
      if (!orphanState || !orphanState.hasOrphan) return;
      confirmDanger({
        title: '清理孤儿数据',
        message: '将删除：学生账号 ' + num(orphanState.orphanAccounts) + ' 个、社团成员 ' +
          num(orphanState.orphanMembers) + ' 条、签到记录 ' + num(orphanState.orphanRecords) +
          ' 条、空班级 ' + num(orphanState.orphanClasses) + ' 个。\n' +
          '只清「花名册里已不存在」的人，在册学生的数据不受影响。此操作不可撤销。',
        requireText: '清理数据',
        confirmText: '校验密码并继续',
        action: async function () {
          var result = await request('/api/roster/orphan-purge', { method: 'POST', body: {} });
          toast('已清理：账号 ' + num(result.accounts) + ' · 成员 ' + num(result.members) +
            ' · 签到 ' + num(result.records) + ' · 空班级 ' + num(result.classes));
          await checkOrphans();
          await loadOverview();
          await loadModules();
        }
      });
    };
    if ($('#orphan-box')) checkOrphans();

    var importBtn = $('#data-import');
    if (importBtn) importBtn.onclick = function () {
      var keys = selectedModules();
      if (!keys.length) { toast('请先勾选要导入的数据模块', 'err'); return; }
      var input = $('#data-file');
      if (!input || !input.files || !input.files.length) {
        toast('请先选择备份文件', 'err');
        return;
      }
      var reader = new FileReader();
      reader.onload = function () {
        var payload;
        try {
          payload = JSON.parse(reader.result);
        } catch (e) {
          toast('备份文件不是有效的 JSON，请确认文件未被改动', 'err');
          return;
        }
        if (!payload || !payload.data) {
          toast('备份文件格式不正确：缺少 data 节点，请使用本系统「导出」生成的文件', 'err');
          return;
        }
        // 导入模块自动收口到备份实际包含的范围：不存在的模块不勾选、不提交，避免清空后无数据回填
        var fileModules = Array.isArray(payload.modules)
          ? payload.modules.slice()
          : Object.keys(payload.data).map(function (k) { return DATA_KEY_MODULE[k] || k; });
        fileModules = fileModules.filter(function (k, i) { return fileModules.indexOf(k) === i; });
        fileModules = fileModules.filter(function (k) {
          return (MODULE_REQUIRED_KEYS[k] || []).every(function (dk) { return Array.isArray(payload.data[dk]); });
        });
        var selectedKeys = keys.filter(function (k) { return fileModules.indexOf(k) >= 0; });
        var skippedKeys = keys.filter(function (k) { return fileModules.indexOf(k) < 0; });
        if (!selectedKeys.length) {
          toast('所选模块均不在备份文件中，请重新勾选或换一个备份文件', 'err');
          return;
        }
        // 自动取消超出备份范围的勾选，让界面与实际导入范围一致
        $$('#data-modules input[data-mod]').forEach(function (box) {
          var k = box.getAttribute('data-mod');
          if (skippedKeys.indexOf(k) >= 0) box.checked = false;
        });
        syncHint();
        var counts = payload.counts || {};
        var summary = fileModules.map(function (k) {
          return moduleName(k) + ' ' + num(counts[keyOfCounts(k, counts)]) + ' 条';
        }).join('；');
        confirmDanger({
          title: '导入备份并覆盖',
          message: '备份导出时间：' + (payload.exportedAt || '未知') + '。\n' +
            '备份包含：' + (summary || '未标注') + '。\n' +
            '本次将清空并重建所选模块：' + moduleNames(selectedKeys) +
            (skippedKeys.length ? '\n已自动排除备份中不包含或数据不完整的模块：' + moduleNames(skippedKeys) : '') +
            '。此操作不可撤销，超管账号会被保留。',
          requireText: '导入数据',
          confirmText: '校验密码并继续',
          action: async function (proof) {
            var danger = await request('/api/webui/danger-token', {
              method: 'POST',
              body: { action: 'import-data', phrase: '重置数据', proof: proof }
            });
            await request('/api/webui/data-import', {
              method: 'POST',
              body: { token: danger.token, modules: selectedKeys, data: payload }
            });
            toast('导入完成：' + moduleNames(selectedKeys));
            await loadOverview();
            await loadModules();
          }
        });
      };
      reader.readAsText(input.files[0]);
    };

    var resetBtn = $('#data-reset');
    if (resetBtn) resetBtn.onclick = function () {
      var keys = selectedModules();
      if (!keys.length) { toast('请先勾选要重置的数据模块', 'err'); return; }
      confirmDanger({
        title: '重置所选模块',
        message: '即将清空：' + moduleNames(keys) + '。\n清空后不可撤销，账号权限与超管不受影响。' +
          '如需留底请先「导出所选」。',
        requireText: '重置数据',
        confirmText: '校验密码并继续',
        action: async function (proof) {
          var danger = await request('/api/webui/danger-token', {
            method: 'POST',
            body: { action: 'reset-data', phrase: '重置数据', proof: proof }
          });
          await request('/api/webui/data-reset', {
            method: 'POST',
            body: { token: danger.token, modules: keys }
          });
          toast('已重置：' + moduleNames(keys) + '，超管账号已保留');
          await loadOverview();
          await loadModules();
        }
      });
    };

    function keyOfCounts(key, counts) {
      var map = { teams: 'teams', attendance: 'sessions', content: 'news', roster: 'roster',
        accounts: 'accounts', config: 'configs', audit: 'auditLogs' };
      return map[key] || key;
    }

    document.addEventListener('change', function (e) {
      if (e.target && e.target.matches && e.target.matches('#data-modules input[data-mod]')) syncHint();
    });

    await loadModules();
    await loadOverview();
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
      return '<div class="access-list-item"><input class="acc-list-input" maxlength="500" value="' + esc(v || '') +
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
        '<input id="acc-public" maxlength="500" value="' + esc(cfg.publicBaseUrl || '') + '" placeholder="https://club.example.com"></label>' +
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

  // 路由切换不重建整页 DOM：关闭全部残留弹窗后只重渲染主区域，避免旧弹窗悬浮误点
  window.addEventListener('hashchange', function () {
    closeAllModals();
    if (!state.token || !state.user) return renderApp();
    var route = currentRoute();
    var allowed = NAV.filter(canVisit).some(function (n) { return n.id === route; });
    if (!allowed) route = 'dashboard';
    renderMain(route);
  });
  applyTheme(currentTheme());
  renderApp();
})();
