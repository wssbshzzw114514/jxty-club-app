// 登录页：学生三步核验（班级→姓名→身份证）+ 教师/管理员账号密码
// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';

import '../../core/theme.dart';
import '../../data/models/models.dart';
import '../../data/repositories/repositories.dart';
import '../../viewmodels/auth_view_model.dart';
import '../widgets/common.dart';
import '../widgets/server_settings.dart';

/// v2.2.2 F-04：登录前置校验（供页面与单元测试复用）
bool isValidPhone(String phone) => RegExp(r'^1[3-9]\d{9}$').hasMatch(phone.trim());

bool isValidIdCard(String idCard) =>
    RegExp(r'^\d{17}[\dX]$').hasMatch(idCard.trim().toUpperCase());

bool isStrongPassword(String pwd) =>
    RegExp(r'^(?=.*[A-Za-z])(?=.*\d).{8,}$').hasMatch(pwd);

class LoginPage extends StatefulWidget {
  const LoginPage({super.key});

  @override
  State<LoginPage> createState() => _LoginPageState();
}

class _LoginPageState extends State<LoginPage> {
  AuthProviders _providers = AuthProviders(wechat: false);

  @override
  void initState() {
    super.initState();
    _loadProviders();
  }

  Future<void> _loadProviders() async {
    try {
      final p = await Repos.auth.providers();
      if (mounted) setState(() => _providers = p);
    } catch (_) {
      // providers 失败不阻塞登录
    }
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthViewModel>();
    return Scaffold(
      body: SafeArea(
        child: Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 420),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  // v2.0 · 方案 C 圆润版 B 学院品牌头：藏青大块 + 圆形校徽 + 衬线校名 + 校训
                  Container(
                    padding: const EdgeInsets.symmetric(vertical: 22, horizontal: 16),
                    decoration: BoxDecoration(
                      color: AppTheme.seed,
                      borderRadius: BorderRadius.circular(16),
                    ),
                    child: Column(
                      children: [
                        Container(
                          width: 52,
                          height: 52,
                          decoration: BoxDecoration(
                            color: Colors.white,
                            shape: BoxShape.circle,
                            border: Border.all(color: AppTheme.accent, width: 1),
                          ),
                          alignment: Alignment.center,
                          child: const Icon(Icons.groups_rounded,
                              size: 28, color: AppTheme.seed),
                        ),
                        const SizedBox(height: 12),
                        const Text('校园社团管理',
                            textAlign: TextAlign.center,
                            style: TextStyle(
                              fontFamily: 'serif',
                              fontSize: 24,
                              fontWeight: FontWeight.w600,
                              color: Color(0xFFF4F0E6),
                            )),
                        const SizedBox(height: 4),
                        const Text('江西铜产业高级技工学校',
                            textAlign: TextAlign.center,
                            style: TextStyle(fontSize: 12, color: Color(0xFFC8A45C))),
                        const SizedBox(height: 12),
                        const Text('厚德笃学 · 强技立身',
                            textAlign: TextAlign.center,
                            style: TextStyle(
                              fontFamily: 'serif',
                              fontSize: 12,
                              letterSpacing: 2,
                              color: Color(0xB3F4F0E6),
                            )),
                      ],
                    ),
                  ),
                  const SizedBox(height: 16),
                  Align(
                    child: InkWell(
                      onTap: () async {
                        final changed = await showServerSettings(context);
                        if (changed && mounted) {
                          setState(() {});
                          _loadProviders();
                        }
                      },
                      borderRadius: BorderRadius.circular(999),
                      child: Repos.isOffline
                          ? Chip(
                              avatar: const Icon(Icons.cloud_off, size: 16),
                              label: const Text('离线演示数据 · 点此连接服务器'),
                              backgroundColor: Colors.orange.shade50,
                              side: BorderSide(color: Colors.orange.shade300),
                              labelStyle: TextStyle(color: Colors.orange.shade900),
                            )
                          : Chip(
                              avatar: const Icon(Icons.cloud_done, size: 16),
                              label: Text(Repos.lastProbe?.version == null ||
                                      Repos.lastProbe!.version!.isEmpty
                                  ? '联网模式 · 点此查看服务器'
                                  : '联网 · 服务端 v${Repos.lastProbe!.version}'),
                              labelStyle: TextStyle(
                                  color: Theme.of(context).colorScheme.primary),
                              side: BorderSide(
                                  color: Theme.of(context).colorScheme.primary),
                            ),
                    ),
                  ),
                  if (Repos.isOffline)
                    Padding(
                      padding: const EdgeInsets.only(top: 8),
                      child: Text(
                        Repos.lastProbe?.ok == false
                            ? '连接服务器失败：${Repos.lastProbe?.error ?? '未知原因'}'
                            : '当前显示的是内置演示数据，不是服务器上的花名册。',
                        textAlign: TextAlign.center,
                        style: TextStyle(
                            fontSize: 12,
                            color: Theme.of(context).colorScheme.error),
                      ),
                    ),
                  const SizedBox(height: 8),
                  // 演示账号只在离线模式展示，避免在联网时误以为要登录这些账号
                  if (Repos.isOffline) _DemoAccounts(),
                  const SizedBox(height: 12),
                  DefaultTabController(
                    length: 2,
                    child: Column(children: [
                      const TabBar(tabs: [
                        Tab(text: '学生 / 社长'),
                        Tab(text: '教师 · 管理员'),
                      ]),
                      const SizedBox(height: 8),
                      Text(
                        '社长用「学生 / 社长」这一栏核验登录，登录后自动进入管理端。',
                        textAlign: TextAlign.center,
                        style: Theme.of(context).textTheme.bodySmall,
                      ),
                      const SizedBox(height: 8),
                      SizedBox(
                        height: 380,
                        child: TabBarView(children: [
                          _StudentLoginForm(auth: auth),
                          _TeacherLoginForm(auth: auth),
                        ]),
                      ),
                    ]),
                  ),
                  if (_providers.wechat) ...[
                    const SizedBox(height: 8),
                    OutlinedButton.icon(
                      onPressed: () =>
                          showTip(context, '微信登录将于 v2 版本开放'),
                      icon: const Icon(Icons.wechat),
                      label: const Text('微信登录'),
                    ),
                  ],
                  if (auth.error != null) ...[
                    const SizedBox(height: 12),
                    Text(auth.error!,
                        textAlign: TextAlign.center,
                        style: TextStyle(
                            color: Theme.of(context).colorScheme.error)),
                  ],
                  const SizedBox(height: 8),
                  TextButton.icon(
                    onPressed: () async {
                      final changed = await showServerSettings(context);
                      if (changed && mounted) {
                        setState(() {});
                        _loadProviders();
                      }
                    },
                    icon: const Icon(Icons.settings_outlined, size: 18),
                    label: const Text('服务器设置'),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

/// 学生登录（v1.8）：手机号 + 密码为日常入口；
/// 首次登录或忘记密码时走「身份证核验绑定」，核对花名册后设置自己的手机号与密码。
class _StudentLoginForm extends StatefulWidget {
  final AuthViewModel auth;
  const _StudentLoginForm({required this.auth});

  @override
  State<_StudentLoginForm> createState() => _StudentLoginFormState();
}

class _StudentLoginFormState extends State<_StudentLoginForm> {
  final _phoneCtrl = TextEditingController();
  final _pwdCtrl = TextEditingController();
  bool _showBind = false;

  @override
  void dispose() {
    _phoneCtrl.dispose();
    _pwdCtrl.dispose();
    super.dispose();
  }

  Future<void> _submitLogin() async {
    final phone = _phoneCtrl.text.trim();
    if (phone.isEmpty || _pwdCtrl.text.isEmpty) {
      showTip(context, '请输入手机号和密码', error: true);
      return;
    }
    if (!isValidPhone(phone)) {
      showTip(context, '手机号格式不正确（应为 11 位大陆手机号）', error: true);
      return;
    }
    final ok = await widget.auth.studentLogin(phone, _pwdCtrl.text);
    if (!ok && mounted) {
      showTip(context, widget.auth.error ?? '登录失败', error: true);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_showBind) {
      return _StudentBindForm(
        auth: widget.auth,
        onBack: () => setState(() => _showBind = false),
      );
    }
    return ListView(children: [
      TextField(
        controller: _phoneCtrl,
        keyboardType: TextInputType.phone,
        decoration: const InputDecoration(
            labelText: '手机号', prefixIcon: Icon(Icons.phone_outlined)),
      ),
      const SizedBox(height: 12),
      TextField(
        controller: _pwdCtrl,
        obscureText: true,
        decoration: const InputDecoration(
            labelText: '密码', prefixIcon: Icon(Icons.lock_outline)),
        onSubmitted: (_) => _submitLogin(),
      ),
      const SizedBox(height: 8),
      FilledButton(
        onPressed: widget.auth.loading ? null : _submitLogin,
        child: widget.auth.loading
            ? const SizedBox(
                width: 20,
                height: 20,
                child: CircularProgressIndicator(strokeWidth: 2))
            : const Text('登录'),
      ),
      const SizedBox(height: 4),
      Align(
        alignment: Alignment.centerRight,
        child: TextButton(
          onPressed: () => setState(() => _showBind = true),
          child: const Text('首次登录？设置手机号和密码'),
        ),
      ),
      const SizedBox(height: 4),
      Text(
        '首次登录需用班级 + 姓名 + 身份证号核对身份，然后设置自己的手机号与密码；'
        '之后用手机号和密码登录。',
        style: Theme.of(context).textTheme.bodySmall,
      ),
    ]);
  }
}

/// 首次绑定 / 忘记密码：核验身份后设置手机号与密码
class _StudentBindForm extends StatefulWidget {
  final AuthViewModel auth;
  final VoidCallback onBack;
  const _StudentBindForm({required this.auth, required this.onBack});

  @override
  State<_StudentBindForm> createState() => _StudentBindFormState();
}

class _StudentBindFormState extends State<_StudentBindForm> {
  final _idCardCtrl = TextEditingController();
  final _phoneCtrl = TextEditingController();
  final _pwdCtrl = TextEditingController();
  final _pwd2Ctrl = TextEditingController();
  List<String> _classes = [];
  List<String> _names = [];
  String? _className;
  String? _realName;
  bool _loadingRoster = false;
  /// v2.2.2 F-04：快速切班级时丢弃旧姓名列表响应，防止覆盖新列表
  int _nameReqSeq = 0;

  @override
  void initState() {
    super.initState();
    _loadClasses();
  }

  @override
  void dispose() {
    _idCardCtrl.dispose();
    _phoneCtrl.dispose();
    _pwdCtrl.dispose();
    _pwd2Ctrl.dispose();
    super.dispose();
  }

  Future<void> _loadClasses() async {
    setState(() => _loadingRoster = true);
    try {
      final classes = await Repos.roster.classes();
      if (mounted) setState(() => _classes = classes);
    } catch (_) {
      if (mounted) showTip(context, '班级列表加载失败', error: true);
    }
    if (mounted) setState(() => _loadingRoster = false);
  }

  Future<void> _loadNames(String className) async {
    final seq = ++_nameReqSeq;
    try {
      final names = await Repos.roster.names(className);
      if (mounted && seq == _nameReqSeq) setState(() => _names = names);
    } catch (_) {
      if (mounted && seq == _nameReqSeq) {
        showTip(context, '学生名单加载失败', error: true);
      }
    }
  }

  Future<void> _submit() async {
    if (_className == null || _realName == null || _idCardCtrl.text.isEmpty) {
      showTip(context, '请完整选择班级、姓名并输入身份证号', error: true);
      return;
    }
    final idCard = _idCardCtrl.text.trim().toUpperCase();
    // v2.2.2 F-04：允许末位 X，数字键盘无法输入 X 的坑改为文本键盘 + 自动大写
    if (!isValidIdCard(idCard)) {
      showTip(context, '身份证号应为 18 位（末位可为 X）', error: true);
      return;
    }
    final phone = _phoneCtrl.text.trim();
    if (!isValidPhone(phone)) {
      showTip(context, '手机号格式不正确（应为 11 位大陆手机号）', error: true);
      return;
    }
    final pwd = _pwdCtrl.text;
    if (!isStrongPassword(pwd)) {
      showTip(context, '密码至少 8 位，且需同时包含字母和数字', error: true);
      return;
    }
    if (pwd != _pwd2Ctrl.text) {
      showTip(context, '两次输入的密码不一致', error: true);
      return;
    }
    final ok = await widget.auth.studentBind(
        _className!, _realName!, idCard, phone, pwd);
    if (!ok && mounted) {
      showTip(context, widget.auth.error ?? '绑定失败', error: true);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_loadingRoster) return const LoadingView(tip: '加载班级…');
    return ListView(children: [
      DropdownButtonFormField<String>(
        initialValue: _className,
        decoration: const InputDecoration(labelText: '选择班级', prefixIcon: Icon(Icons.class_)),
        items: _classes
            .map((c) => DropdownMenuItem(value: c, child: Text(c)))
            .toList(),
        onChanged: (v) => setState(() {
          _className = v;
          _realName = null;
          _names = [];
          if (v != null) _loadNames(v);
        }),
      ),
      const SizedBox(height: 12),
      DropdownButtonFormField<String>(
        initialValue: _realName,
        decoration: const InputDecoration(
            labelText: '选择姓名', prefixIcon: Icon(Icons.person_outline)),
        items: _names
            .map((n) => DropdownMenuItem(value: n, child: Text(n)))
            .toList(),
        onChanged: _className == null
            ? null
            : (v) => setState(() => _realName = v),
      ),
      const SizedBox(height: 12),
      TextField(
        controller: _idCardCtrl,
        obscureText: true,
        keyboardType: TextInputType.text,
        maxLength: 18,
        inputFormatters: [
          LengthLimitingTextInputFormatter(18),
          const _UppercaseTextFormatter(),
        ],
        decoration: const InputDecoration(
            labelText: '身份证号（用于核对身份，末位 X 自动大写）',
            prefixIcon: Icon(Icons.badge_outlined)),
      ),
      const SizedBox(height: 12),
      TextField(
        controller: _phoneCtrl,
        keyboardType: TextInputType.phone,
        decoration: const InputDecoration(
            labelText: '手机号（登录用）', prefixIcon: Icon(Icons.phone_outlined)),
      ),
      const SizedBox(height: 12),
      TextField(
        controller: _pwdCtrl,
        obscureText: true,
        decoration: const InputDecoration(
            labelText: '设置密码（至少 8 位，含字母和数字）',
            prefixIcon: Icon(Icons.lock_outline)),
      ),
      const SizedBox(height: 12),
      TextField(
        controller: _pwd2Ctrl,
        obscureText: true,
        decoration: const InputDecoration(
            labelText: '确认密码', prefixIcon: Icon(Icons.lock_outline)),
        onSubmitted: (_) => _submit(),
      ),
      const SizedBox(height: 8),
      FilledButton(
        onPressed: widget.auth.loading ? null : _submit,
        child: widget.auth.loading
            ? const SizedBox(
                width: 20,
                height: 20,
                child: CircularProgressIndicator(strokeWidth: 2))
            : const Text('核对身份并绑定'),
      ),
      const SizedBox(height: 4),
      Align(
        alignment: Alignment.centerRight,
        child: TextButton(
          onPressed: widget.onBack,
          child: const Text('返回手机号登录'),
        ),
      ),
    ]);
  }
}

/// 身份证末位 X 自动转大写（输入 x 也能通过 ^\d{17}[\dX]$ 校验）
class _UppercaseTextFormatter extends TextInputFormatter {
  const _UppercaseTextFormatter();

  @override
  TextEditingValue formatEditUpdate(
    TextEditingValue oldValue,
    TextEditingValue newValue,
  ) =>
      newValue.text == newValue.text.toUpperCase()
          ? newValue
          : newValue.copyWith(text: newValue.text.toUpperCase());
}

/// 教师 / 管理员账号密码登录
class _TeacherLoginForm extends StatefulWidget {
  final AuthViewModel auth;
  const _TeacherLoginForm({required this.auth});

  @override
  State<_TeacherLoginForm> createState() => _TeacherLoginFormState();
}

class _TeacherLoginFormState extends State<_TeacherLoginForm> {
  final _userCtrl = TextEditingController();
  final _pwdCtrl = TextEditingController();

  Future<void> _submit() async {
    if (_userCtrl.text.isEmpty || _pwdCtrl.text.isEmpty) {
      showTip(context, '请输入账号和密码', error: true);
      return;
    }
    final ok = await widget.auth
        .teacherLogin(_userCtrl.text.trim(), _pwdCtrl.text.trim());
    if (!ok && mounted) {
      showTip(context, widget.auth.error ?? '登录失败', error: true);
    }
  }

  @override
  Widget build(BuildContext context) {
    return ListView(children: [
      TextField(
        controller: _userCtrl,
        decoration: const InputDecoration(
            labelText: '账号', prefixIcon: Icon(Icons.account_circle_outlined)),
      ),
      const SizedBox(height: 12),
      TextField(
        controller: _pwdCtrl,
        obscureText: true,
        decoration: const InputDecoration(
            labelText: '密码', prefixIcon: Icon(Icons.lock_outline)),
        onSubmitted: (_) => _submit(),
      ),
      const SizedBox(height: 8),
      Text('管理员创建的初始账号，登录后可在"我的"修改密码',
          style: Theme.of(context).textTheme.bodySmall),
      const SizedBox(height: 12),
      FilledButton(
        onPressed: widget.auth.loading ? null : _submit,
        child: widget.auth.loading
            ? const SizedBox(
                width: 20,
                height: 20,
                child: CircularProgressIndicator(strokeWidth: 2))
            : const Text('登录'),
      ),
    ]);
  }
}

/// 内置演示账号（离线测试模式下可用）：点击右侧图标复制完整凭证
class _DemoAccounts extends StatelessWidget {
  const _DemoAccounts();

  static const _accounts = <(String, String)>[
    ('管理员', 'admin / 123456'),
    ('教师', 'teacher / 123456'),
    ('学生', '计算机2401 / 张明 / 360101200901010011'),
    ('学生', '计算机2401 / 李欣 / 360101200901010012'),
    ('学生', '数控2302 / 王浩 / 360101200901010013'),
  ];

  @override
  Widget build(BuildContext context) {
    return ExpansionTile(
      tilePadding: const EdgeInsets.symmetric(horizontal: 8),
      leading: Icon(Icons.key_outlined,
          size: 20, color: Theme.of(context).colorScheme.primary),
      title: const Text('内置演示账号（点击复制）',
          style: TextStyle(fontSize: 13)),
      children: [
        for (final (role, credential) in _accounts)
          ListTile(
            dense: true,
            visualDensity: VisualDensity.compact,
            title: Text('$role：$credential',
                style: const TextStyle(fontSize: 12)),
            trailing: IconButton(
              icon: const Icon(Icons.copy, size: 18),
              tooltip: '复制凭证',
              onPressed: () async {
                await Clipboard.setData(ClipboardData(text: credential));
                if (context.mounted) {
                  showTip(context, '已复制：$credential');
                }
              },
            ),
          ),
      ],
    );
  }
}
