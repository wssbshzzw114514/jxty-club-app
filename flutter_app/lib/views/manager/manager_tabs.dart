// 教师&社长端"管理"Tab：先选我管理的社团，再进入各管理功能
// Flutter 3.47 起弃用 material.dart 并建议改用独立包 material_ui；本项目未声明该依赖（非 SDK 内置），
// 保留 Flutter 内置 material.dart 以避免新增外部依赖与运行期/测试兼容风险。
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../viewmodels/manager_admin_viewmodels.dart';
import '../widgets/brand_scaffold.dart';
import '../widgets/common.dart';

class ManagerManageTab extends StatefulWidget {
  const ManagerManageTab({super.key});

  @override
  State<ManagerManageTab> createState() => _ManagerManageTabState();
}

class _ManagerManageTabState extends State<ManagerManageTab> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<ManagerViewModel>().loadTeams();
    });
  }

  @override
  Widget build(BuildContext context) {
    final vm = context.watch<ManagerViewModel>();
    return BrandScaffold(
      title: '社团管理',
      subtitle: '选择社团 · 进入成员、活动、考勤与审批',
      body: vm.loading
          ? const LoadingView()
          : vm.myTeams.isEmpty
              ? ErrorView(
                  message: vm.error ?? '您还没有管理的社团，请联系管理员绑定',
                  icon: Icons.group_off_outlined)
              : ListView(padding: const EdgeInsets.all(12), children: [
                  Card(
                    child: Padding(
                      padding: const EdgeInsets.symmetric(horizontal: 12),
                      child: DropdownButtonHideUnderline(
                        child: DropdownButton<int>(
                          value: vm.currentTeam?.id,
                          isExpanded: true,
                          hint: const Text('选择我管理的社团'),
                          items: vm.myTeams
                              .map((t) => DropdownMenuItem(
                                  value: t.id, child: Text(t.teamName)))
                              .toList(),
                          onChanged: (v) {
                            final team =
                                vm.myTeams.where((t) => t.id == v).firstOrNull;
                            if (team != null) vm.selectTeam(team);
                          },
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(height: 8),
                  _entry(context, Icons.people_outline, '成员管理',
                      '查看成员、调整角色、移除成员', () => context.push('/manager/members')),
                  _entry(context, Icons.event_note_outlined, '活动发布与管理',
                      '发布活动、查看报名名单与核销', () => context.push('/manager/activities')),
                  _entry(context, Icons.qr_code_2_outlined, '考勤中心',
                      '发起签到、二维码/签到码/手动点名、历史场次',
                      () => context.push('/manager/attendance')),
                  _entry(context, Icons.pending_actions_outlined, '请假审批',
                      '审批学生的请假申请', () => context.push('/manager/approvals')),
                  _entry(context, Icons.person_add_alt_outlined, '加入审批',
                      '审批学生的入团申请', () => context.push('/manager/join-approvals')),
                  _entry(context, Icons.logout_outlined, '退出审批',
                      '审批学生的退团申请', () => context.push('/manager/quit-approvals')),
                  _entry(context, Icons.insights_outlined, '报表查询',
                      '按周期查看出勤报表', () => context.push('/manager/reports')),
                  // v1.10：多社团场次 / 报表工具
                  _entry(context, Icons.dashboard_customize_outlined, '多社团考勤',
                      '跨社团筛选场次、只看进行中',
                      () => context.push('/manager/multi-sessions')),
                  _entry(context, Icons.table_chart_outlined, '报表工具',
                      '逐人明细、个人档案、连续缺勤预警',
                      () => context.push('/manager/report-tools')),
                ]),
    );
  }

  Widget _entry(BuildContext context, IconData icon, String title,
          String subtitle, VoidCallback onTap) =>
      Card(
        clipBehavior: Clip.antiAlias,
        child: ListTile(
          leading: Icon(icon, color: Theme.of(context).colorScheme.primary),
          title: Text(title),
          subtitle: Text(subtitle),
          trailing: const Icon(Icons.chevron_right),
          onTap: onTap,
        ),
      );
}
