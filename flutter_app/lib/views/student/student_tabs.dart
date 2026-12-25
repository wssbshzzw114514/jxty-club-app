// 学生端五个 Tab：首页 / 社团 / 活动 / 消息 / 我的
import 'dart:async';

// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../core/session.dart';
import '../../data/models/models.dart';
import '../../data/repositories/repositories.dart';
import '../../viewmodels/auth_view_model.dart';
import '../../viewmodels/student_viewmodels.dart';
import '../widgets/brand_scaffold.dart';
import '../widgets/common.dart';
import '../widgets/server_settings.dart';

/// 首页：轮播图 + 公告跑马灯 + 推荐社团 + 最新活动
class StudentHomeTab extends StatefulWidget {
  const StudentHomeTab({super.key});

  @override
  State<StudentHomeTab> createState() => _StudentHomeTabState();
}

class _StudentHomeTabState extends State<StudentHomeTab> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<HomeViewModel>().load();
    });
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<HomeViewModel>();
    final data = vm.data;
    return BrandScaffold(
      title: '首页',
      subtitle: '校园社团管理 · 发现你的热爱',
      body: _buildBody(context, vm, data),
    );
  }

  Widget _buildBody(
          BuildContext context, HomeViewModel vm, HomeBootstrap? data) =>
      RefreshIndicator(
        onRefresh: vm.load,
        child: vm.loading && data == null
            ? const LoadingView()
            : vm.error != null && data == null
                ? ErrorView(message: vm.error!, onRetry: vm.load)
                : ListView(padding: const EdgeInsets.all(12), children: [
                    if (data != null && data.welcome.isNotEmpty)
                      Padding(
                        padding: const EdgeInsets.only(bottom: 12),
                        child: Text(data.welcome,
                            style: Theme.of(context).textTheme.titleMedium),
                      ),
                    if (data != null && data.carousels.isNotEmpty)
                      _Carousel(images: data.carousels),
                    const SizedBox(height: 12),
                    if (data != null && data.notices.isNotEmpty)
                      _NoticeMarquee(notices: data.notices),
                    const SizedBox(height: 16),
                    _sectionTitle(context, '推荐社团', onMore: () => context.go('/student/clubs')),
                    if (data == null || data.recommendTeams.isEmpty)
                      const Padding(
                        padding: EdgeInsets.all(16),
                        child: Text('暂无推荐社团'),
                      )
                    else
                      SizedBox(
                        height: 150,
                        child: ListView.separated(
                          scrollDirection: Axis.horizontal,
                          itemCount: data.recommendTeams.length,
                          separatorBuilder: (_, _) => const SizedBox(width: 10),
                          itemBuilder: (_, i) => _TeamCard(
                              team: data.recommendTeams[i],
                              onTap: () => context
                                  .push('/club/${data.recommendTeams[i].id}')),
                        ),
                      ),
                    const SizedBox(height: 16),
                    _sectionTitle(context, '最新活动',
                        onMore: () => context.go('/student/activities')),
                    if (data == null || data.latestActivities.isEmpty)
                      const Padding(
                        padding: EdgeInsets.all(16),
                        child: Text('暂无活动'),
                      )
                    else
                      ...data.latestActivities.map((n) => Card(
                            clipBehavior: Clip.antiAlias,
                            child: ListTile(
                              leading: const Icon(Icons.event_available_outlined),
                              title: Text(n.title),
                              subtitle: Text(
                                  '${n.teamName ?? ''} ${n.startTime ?? ''}'),
                              onTap: () => context.push('/activity/${n.id}'),
                            ),
                          )),
                  ]),
      );

  Widget _sectionTitle(BuildContext context, String title,
          {VoidCallback? onMore}) =>
      Row(children: [
        Text(title, style: Theme.of(context).textTheme.titleMedium),
        const Spacer(),
        if (onMore != null)
          TextButton(onPressed: onMore, child: const Text('更多')),
      ]);
}

/// 轮播图
class _Carousel extends StatefulWidget {
  final List<({String imageUrl, String? linkUrl})> images;
  const _Carousel({required this.images});

  @override
  State<_Carousel> createState() => _CarouselState();
}

class _CarouselState extends State<_Carousel> {
  final _ctrl = PageController();
  int _index = 0;
  Timer? _timer;

  @override
  void initState() {
    super.initState();
    _timer = Timer.periodic(const Duration(seconds: 4), (_) {
      if (!mounted || widget.images.length < 2) return;
      _index = (_index + 1) % widget.images.length;
      _ctrl.animateToPage(_index,
          duration: const Duration(milliseconds: 300), curve: Curves.easeInOut);
    });
  }

  @override
  void dispose() {
    _timer?.cancel();
    _ctrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => ClipRRect(
        borderRadius: BorderRadius.circular(12),
        child: SizedBox(
          height: 160,
          child: Stack(children: [
            PageView.builder(
              controller: _ctrl,
              itemCount: widget.images.length,
              onPageChanged: (i) => setState(() => _index = i),
              itemBuilder: (_, i) => Image.network(
                widget.images[i].imageUrl,
                fit: BoxFit.cover,
                width: double.infinity,
                errorBuilder: (_, _, _) => Container(
                  color: Theme.of(context).colorScheme.primaryContainer,
                  alignment: Alignment.center,
                  child: const Icon(Icons.image_outlined, size: 40),
                ),
              ),
            ),
            Positioned(
              bottom: 8,
              left: 0,
              right: 0,
              child: Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: List.generate(
                    widget.images.length,
                    (i) => Container(
                          margin: const EdgeInsets.symmetric(horizontal: 3),
                          width: 6,
                          height: 6,
                          decoration: BoxDecoration(
                            shape: BoxShape.circle,
                            color: i == _index
                                ? Theme.of(context).colorScheme.primary
                                : Colors.white54,
                          ),
                        )),
              ),
            ),
          ]),
        ),
      );
}

/// 公告跑马灯
class _NoticeMarquee extends StatefulWidget {
  final List<News> notices;
  const _NoticeMarquee({required this.notices});

  @override
  State<_NoticeMarquee> createState() => _NoticeMarqueeState();
}

class _NoticeMarqueeState extends State<_NoticeMarquee> {
  final _scrollCtrl = ScrollController();
  Timer? _timer;
  double _offset = 0;

  @override
  void initState() {
    super.initState();
    _timer = Timer.periodic(const Duration(milliseconds: 60), (_) {
      if (!mounted || !_scrollCtrl.hasClients) return;
      _offset += 1;
      if (_offset >= _scrollCtrl.position.maxScrollExtent) _offset = 0;
      _scrollCtrl.jumpTo(_offset);
    });
  }

  @override
  void dispose() {
    _timer?.cancel();
    _scrollCtrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final text = widget.notices.map((n) => '【${n.title}】').join('    ');
    return Card(
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
        child: Row(children: [
          Icon(Icons.campaign_outlined,
              size: 18, color: Theme.of(context).colorScheme.primary),
          const SizedBox(width: 8),
          Expanded(
            child: SizedBox(
              height: 20,
              child: SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                controller: _scrollCtrl,
                child: Text(text, maxLines: 1,
                    style: Theme.of(context).textTheme.bodySmall),
              ),
            ),
          ),
        ]),
      ),
    );
  }
}

class _TeamCard extends StatelessWidget {
  final Team team;
  final VoidCallback onTap;
  const _TeamCard({required this.team, required this.onTap});

  @override
  Widget build(BuildContext context) => SizedBox(
        width: 130,
        child: Card(
          clipBehavior: Clip.antiAlias,
          child: InkWell(
            onTap: onTap,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                CoverImage(url: team.cover, fallbackText: team.teamName, height: 80),
                Padding(
                  padding: const EdgeInsets.all(8),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(team.teamName,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: Theme.of(context).textTheme.bodyMedium),
                      Text('${team.memberCount} 人',
                          style: Theme.of(context).textTheme.bodySmall),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      );
}

/// 社团 Tab：分类筛选 + 列表
class ClubsTab extends StatefulWidget {
  const ClubsTab({super.key});

  @override
  State<ClubsTab> createState() => _ClubsTabState();
}

class _ClubsTabState extends State<ClubsTab> {
  final _searchCtrl = TextEditingController();

  /// 申请成立社团：弹管理员联系方式（v1.4 一.5）
  Future<void> _applyFound() async {
    String name = '社团管理员';
    String phone = '';
    try {
      final c = await Repos.config.adminContact();
      name = c.name;
      phone = c.phone;
    } catch (_) {}
    if (!mounted) return;
    await showDialog<void>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('申请成立社团'),
        content: Column(mainAxisSize: MainAxisSize.min, children: [
          const Text('社团成立需联系管理员办理，请联系：'),
          const SizedBox(height: 12),
          ListTile(
            leading: const Icon(Icons.admin_panel_settings_outlined),
            title: Text(name),
            subtitle: Text(phone.isEmpty ? '暂未配置联系方式' : phone),
          ),
        ]),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(ctx), child: const Text('关闭')),
          if (phone.isNotEmpty)
            FilledButton.icon(
              onPressed: () async {
                await Clipboard.setData(ClipboardData(text: phone));
                if (ctx.mounted) Navigator.pop(ctx);
                if (mounted) showTip(context, '手机号已复制');
              },
              icon: const Icon(Icons.copy_outlined),
              label: const Text('复制手机号'),
            ),
        ],
      ),
    );
  }

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<ClubBrowseViewModel>().init();
    });
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<ClubBrowseViewModel>();
    return BrandScaffold(
      title: '社团',
      subtitle: '探索社团 · 找到志同道合的伙伴',
      // v1.4：申请成立社团改为联系管理员（弹管理员联系方式）
      floatingActionButton: FloatingActionButton.extended(
        onPressed: _applyFound,
        icon: const Icon(Icons.add_business_outlined),
        label: const Text('申请成立社团'),
      ),
      body: Column(children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(12, 8, 12, 0),
          child: TextField(
            controller: _searchCtrl,
            decoration: InputDecoration(
              hintText: '搜索社团名称',
              prefixIcon: const Icon(Icons.search),
              suffixIcon: IconButton(
                icon: const Icon(Icons.send_outlined),
                onPressed: () => vm.search(_searchCtrl.text.trim()),
              ),
            ),
            onSubmitted: (v) => vm.search(v.trim()),
          ),
        ),
        SizedBox(
          height: 44,
          child: ListView(
            scrollDirection: Axis.horizontal,
            padding: const EdgeInsets.symmetric(horizontal: 12),
            children: [
              Padding(
                padding: const EdgeInsets.only(right: 8),
                child: ChoiceChip(
                  label: const Text('全部'),
                  selected: vm.selectedCategoryId == null,
                  onSelected: (_) => vm.selectCategory(null),
                ),
              ),
              ...vm.categories.map((c) => Padding(
                    padding: const EdgeInsets.only(right: 8),
                    child: ChoiceChip(
                      label: Text(c.categoryName),
                      selected: vm.selectedCategoryId == c.id,
                      onSelected: (_) => vm.selectCategory(c.id),
                    ),
                  )),
            ],
          ),
        ),
        Expanded(
          child: vm.loading
              ? const LoadingView()
              : vm.error != null && vm.teams.isEmpty
                  ? ErrorView(message: vm.error!, onRetry: vm.loadTeams)
                  : RefreshIndicator(
                      onRefresh: vm.loadTeams,
                      child: ListView.builder(
                        padding: const EdgeInsets.all(12),
                        itemCount: vm.teams.length,
                        itemBuilder: (_, i) {
                          final t = vm.teams[i];
                          return Card(
                            clipBehavior: Clip.antiAlias,
                            child: InkWell(
                              onTap: () => context.push('/club/${t.id}'),
                              child: Row(children: [
                                CoverImage(
                                    url: t.cover,
                                    fallbackText: t.teamName,
                                    height: 80),
                                const SizedBox(width: 12),
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    children: [
                                      Text(t.teamName,
                                          style: Theme.of(context)
                                              .textTheme
                                              .titleSmall),
                                      const SizedBox(height: 4),
                                      Text(
                                          '${t.categoryName ?? '未分类'} · ${t.memberCount} 人',
                                          style: Theme.of(context)
                                              .textTheme
                                              .bodySmall),
                                    ],
                                  ),
                                ),
                                const Icon(Icons.chevron_right),
                                const SizedBox(width: 8),
                              ]),
                            ),
                          );
                        },
                      ),
                    ),
        ),
      ]),
    );
  }
}

/// 活动 Tab：活动列表
class ActivitiesTab extends StatefulWidget {
  const ActivitiesTab({super.key});

  @override
  State<ActivitiesTab> createState() => _ActivitiesTabState();
}

class _ActivitiesTabState extends State<ActivitiesTab> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<ActivityViewModel>().loadActivities();
    });
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<ActivityViewModel>();
    return BrandScaffold(
      title: '活动',
      subtitle: '最新活动 · 报名参与校园社团活动',
      body: vm.loading
          ? const LoadingView()
          : vm.error != null && vm.activities.isEmpty
              ? ErrorView(message: vm.error!, onRetry: vm.loadActivities)
              : RefreshIndicator(
                  onRefresh: vm.loadActivities,
                  child: ListView.builder(
                    padding: const EdgeInsets.all(12),
                    itemCount: vm.activities.length,
                    itemBuilder: (_, i) {
                      final n = vm.activities[i];
                      return Card(
                        clipBehavior: Clip.antiAlias,
                        child: ListTile(
                          leading: const Icon(Icons.event_note_outlined),
                          title: Text(n.title),
                          subtitle: Text(
                              '${n.teamName ?? ''}\n${n.startTime ?? ''} ${n.location ?? ''}'
                                  .trim(),
                              maxLines: 2),
                          isThreeLine: true,
                          onTap: () => context.push('/activity/${n.id}'),
                        ),
                      );
                    },
                  ),
                ),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: () => context.push('/me/signups'),
        icon: const Icon(Icons.fact_check_outlined),
        label: const Text('我的报名'),
      ),
    );
  }
}

/// 消息 Tab：站内通知
class MessagesTab extends StatefulWidget {
  const MessagesTab({super.key});

  @override
  State<MessagesTab> createState() => _MessagesTabState();
}

class _MessagesTabState extends State<MessagesTab> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<NotificationViewModel>().load();
    });
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<NotificationViewModel>();
    return BrandScaffold(
      title: '消息',
      subtitle: '通知与提醒',
      actions: [
        TextButton(
          onPressed: vm.items.any((n) => !n.read) ? vm.readAll : null,
          child: const Text('全部已读'),
        ),
      ],
      body: vm.loading
          ? const LoadingView()
          : vm.items.isEmpty
              ? const ErrorView(message: '暂无消息', icon: Icons.mark_email_read_outlined)
              : RefreshIndicator(
                  onRefresh: vm.load,
                  child: ListView.builder(
                    itemCount: vm.items.length,
                    itemBuilder: (_, i) {
                      final n = vm.items[i];
                      return ListTile(
                        leading: Icon(
                          n.read
                              ? Icons.mail_outline
                              : Icons.mark_email_unread_outlined,
                          color: n.read
                              ? null
                              : Theme.of(context).colorScheme.primary,
                        ),
                        title: Text(n.title,
                            style: n.read
                                ? null
                                : const TextStyle(fontWeight: FontWeight.bold)),
                        subtitle:
                            Text(n.content ?? '', maxLines: 2, overflow: TextOverflow.ellipsis),
                        trailing: Text(n.createTime ?? '',
                            style: Theme.of(context).textTheme.bodySmall),
                        onTap: () => vm.read(n.id),
                      );
                    },
                  ),
                ),
    );
  }
}

/// 我的 Tab：资料 + 功能入口
class ProfileTab extends StatefulWidget {
  const ProfileTab({super.key});

  @override
  State<ProfileTab> createState() => _ProfileTabState();
}

class _ProfileTabState extends State<ProfileTab> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<ProfileViewModel>().load();
    });
  }

  Future<void> _changePassword() async {
    final oldCtrl = TextEditingController();
    final newCtrl = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('修改密码'),
        content: Column(mainAxisSize: MainAxisSize.min, children: [
          TextField(
              controller: oldCtrl,
              obscureText: true,
              decoration: const InputDecoration(labelText: '原密码')),
          const SizedBox(height: 8),
          TextField(
              controller: newCtrl,
              obscureText: true,
              decoration: const InputDecoration(labelText: '新密码')),
        ]),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('取消')),
          FilledButton(
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('确认')),
        ],
      ),
    );
    if (ok == true && mounted) {
      if (newCtrl.text.trim().length < 8) {
        showTip(context, '新密码至少 8 位', error: true);
        return;
      }
      try {
        final api = Repos.apiClient;
        if (api == null) {
          showTip(context, '离线演示模式不支持修改密码', error: true);
          return;
        }
        await api.put('/api/user/password', data: {
          'oldPassword': oldCtrl.text,
          'newPassword': newCtrl.text.trim(),
        });
        if (mounted) showTip(context, '密码已修改');
      } catch (e) {
        if (mounted) showTip(context, e.toString(), error: true);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthViewModel>();
    final vm = context.watch<ProfileViewModel>();
    final kindLabel =
        auth.userKind == 2 ? '管理员' : auth.userKind == 1 ? '教师' : '学生';
    // v1.8（需求 8）：教师与管理员账号不需要扫码签到、我的报名、请假说明。
    // 学生社长仍是学生身份（userKind=0），这些入口要保留 —— 否则社长无法参加别的社团活动。
    final isStaff = auth.userKind == 1 || auth.userKind == 2;
    return BrandScaffold(
      title: '我的',
      subtitle: '个人中心 · 账号与设置',
      body: ListView(children: [
        const SizedBox(height: 16),
        CircleAvatar(
          radius: 32,
          child: Text(auth.nickname.isEmpty ? '?' : auth.nickname.characters.first),
        ),
        const SizedBox(height: 8),
        Text(auth.nickname,
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.titleMedium),
        Text(kindLabel,
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.bodySmall),
        const SizedBox(height: 16),
        if (!isStaff) ...[
          ListTile(
            leading: const Icon(Icons.qr_code_scanner_outlined),
            title: const Text('扫码签到'),
            subtitle: const Text('扫描社团二维码或输入 6 位签到码'),
            onTap: () => context.push('/scan'),
          ),
          const Divider(),
        ],
        ListTile(
          leading: const Icon(Icons.groups_outlined),
          title: Text(Session.userKind == 2 ? '全部社团（可直管）' : '我的社团'),
          subtitle: Text(Session.userKind == 2
              ? '管理员无需入社即可管理任意社团'
              : (vm.myTeams.map((t) => t.teamName).join('、').isEmpty
                  ? '暂未加入社团'
                  : vm.myTeams.map((t) => t.teamName).join('、'))),
          onTap: () => context.push('/me/clubs'),
        ),
        if (!isStaff) ...[
          ListTile(
            leading: const Icon(Icons.fact_check_outlined),
            title: const Text('我的报名'),
            onTap: () => context.push('/me/signups'),
          ),
        ],
        if (!isStaff) ...[
          ListTile(
            leading: const Icon(Icons.assignment_turned_in_outlined),
            title: const Text('我的考勤记录'),
            onTap: () => context.push('/me/attendance'),
          ),
          // v1.12 BUG-01：恢复请假申请入口（服务端接口完整，v1.3 隐藏后链路断裂）
          ListTile(
            leading: const Icon(Icons.event_busy_outlined),
            title: const Text('请假申请'),
            subtitle: const Text('提交后由社长 / 指导教师审批'),
            onTap: () => context.push('/leave/apply'),
          ),
          ListTile(
            leading: const Icon(Icons.history_edu_outlined),
            title: const Text('我的请假记录'),
            onTap: () => context.push('/leave/mine'),
          ),
        ],
        // v1.10：学生按所属社团联系教师/社长；教师联系管理员；社长自助改号
        if (!isStaff)
          ListTile(
            leading: const Icon(Icons.contact_support_outlined),
            title: const Text('联系教师 / 社长'),
            subtitle: const Text('按所属社团自动匹配，未配教师时回落社长'),
            onTap: () => context.push('/me/contacts'),
          ),
        if (auth.userKind == 1)
          ListTile(
            leading: const Icon(Icons.admin_panel_settings_outlined),
            title: const Text('联系管理员'),
            onTap: () => context.push('/me/contacts/admins'),
          ),
        // BUG-15：仅学生身份且确实管理社团时显示「我的社长信息」
        if (auth.userKind == 0 && vm.myTeams.isNotEmpty)
          ListTile(
            leading: const Icon(Icons.badge_outlined),
            title: const Text('我的社长信息'),
            subtitle: const Text('查看担任社长的社团、修改联系电话'),
            onTap: () => context.push('/me/president'),
          ),
        ListTile(
          leading: const Icon(Icons.lock_outline),
          title: const Text('修改密码'),
          onTap: _changePassword,
        ),
        ListTile(
          leading: const Icon(Icons.settings_outlined),
          title: const Text('服务器设置'),
          subtitle: const Text('修改后端 API 地址，切换局域网/云端服务器'),
          onTap: () => showServerSettings(context),
        ),
        // v2.2.0：本机运行日志查看与导出
        ListTile(
          leading: const Icon(Icons.receipt_long_outlined),
          title: const Text('诊断日志'),
          subtitle: const Text('查看与导出运行日志，连接或操作失败时便于排查'),
          onTap: () => context.push('/logs'),
        ),
        const SizedBox(height: 16),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16),
          child: OutlinedButton.icon(
            onPressed: () async {
              await auth.logout();
            },
            icon: const Icon(Icons.logout),
            label: const Text('退出登录'),
          ),
        ),
      ]),
    );
  }
}
