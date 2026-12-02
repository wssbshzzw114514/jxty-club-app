# 校园社团管理软件（jxty-club-app）

江西铜产业高级技工学校 · 校园社团管理软件 **v1**。一个 Flutter APK 按账号角色渲染三端功能；Spring Boot 后端本地零依赖运行（H2 文件库），预留一行切换 MySQL 上云。

> 开源协议：**MIT**（允许任何人自由修改、分发、商用）。后端基座衍生自 [ProphetSAMA/wsssfun-ClubManag](https://github.com/ProphetSAMA/wsssfun-ClubManag)（同为 MIT，已保留署名），APP 页面结构参考 [AryaShah07/ClubVerse](https://github.com/AryaShah07/ClubVerse) 与 [GSM-MSG/GCMS-Android](https://github.com/GSM-MSG/GCMS-Android)（均为 MIT，仅参考未复制代码）。

## 功能

| 角色 | 功能 |
| --- | --- |
| **管理员** | 教师管理（建号/绑定社团）、社团与分类管理、社团成立审批、按学期批量导入花名册（班级/姓名/身份证号）、软件自定义（轮播图/公告/欢迎语）、考勤报表周期配置（每天~每月）、全校考勤数据总览 |
| **教师 & 学生社长**（完全同权同界面） | 社团人员增减、活动发布与报名名单、**考勤中心**（发起场次：限时二维码/限时签到码/手动点名，迟到线可配，实时名单，结束场次）、请假审批、按周期查询考勤报表与 CSV 导出 |
| **学生** | 花名册核验登录（选班级→选姓名→输身份证号）、浏览社团与申请加入、活动报名、扫码/输入签到码打卡、请假申请、我的考勤记录、站内通知 |

**考勤防作弊**：一人一签数据库唯一约束；二维码 token 为 `HMAC(sessionId|expire)` 签名、过期即废，截屏转发无效；一切时限以服务端时间为准（接口返回 `serverTime` 校准手机时钟）；签到码可轮换；迟到按场次 `lateMinutes` 判定。**请假获批的场次不计缺勤**，报表统计出勤/缺勤/迟到/请假/出勤率。

## 技术栈

- APP：Flutter 3.50（Dart 3.14）、dio、go_router、provider、mobile_scanner、qr_flutter、file_picker、share_plus
- 后端：Spring Boot 3.3 / Java 17 / MyBatis-Plus / JJWT / Apache POI；本地 H2（MySQL 模式）或 MySQL 8
- 统一返回：`{"code":200,"msg":...,"data":...}`；接口契约见 [`docs/接口对照表.md`](../社团管理软件%20江西铜产业高级技工学校/docs/接口对照表.md)（主工作区）

## 目录结构

```
Club Management/
├── backend/                 # Spring Boot 后端（源自 wsssfun-ClubManag，MIT）
│   ├── db/                  # schema.sql / migration-v1.sql / seed-admin.sql / seed-demo.sql / clear-demo.sql
│   ├── Dockerfile           # 上云预留（v1 本地不依赖）
│   └── src/...
├── flutter_app/             # Flutter APP
│   ├── lib/core|data|viewmodels|views
│   └── assets/mock/         # 契约 §4 的 mock JSON（USE_MOCK=true 演示包用）
├── docker-compose.yml       # 上云编排：backend + mysql:8
├── LICENSE                  # MIT（含基座版权声明）
└── README.md
```

主工作区（交付物）：`apk/` 放 APK 与版本说明，`logs/` 工作日志，`docs/` 需求/契约/验收文档，`plans/` 计划。本机完整路径索引见主工作区 [`PROJECT_PATHS.md`](../社团管理软件%20江西铜产业高级技工学校/PROJECT_PATHS.md)（模型开工先读）。

## 快速开始（本地开发）

### 1. 后端（Windows，工具装在 `E:\DevTools`）

```bash
cd backend
export JAVA_HOME="E:/DevTools/Java/jdk-17"
export PATH="/e/DevTools/Java/jdk-17/bin:$PATH"
export JWT_SECRET="换成至少32字节的随机字符串"
export UPLOAD_PATH="./data/images/"
# 可选：开箱演示数据（虚构花名册/社团/公告）
export DATA_LOCATIONS="file:./db/seed-admin.sql,file:./db/seed-demo.sql"
./mvnw.cmd spring-boot:run
```

启动后：Swagger `http://localhost:8888/swagger-ui/index.html`，H2 控制台 `/h2-console`（JDBC `jdbc:h2:file:./data/club`）。默认管理员 `admin / 123456`（**首次部署请改密码**）。

### 2. APP

```bash
cd flutter_app
export PATH="/e/DevTools/flutter/bin:/e/DevTools/Java/jdk-17/bin:$PATH"
export ANDROID_HOME="E:/DevTools/Android"
flutter pub get
flutter run                          # 真机/模拟器
flutter build apk --release          # 正式包（默认连真实后端）
# 演示包（不依赖后端，读 mock 数据）：
flutter build apk --release --dart-define=USE_MOCK=true
```

- 打包默认 API 地址 `http://192.168.1.100:8888`，可用 `--dart-define=API_BASE=http://<电脑局域网IP>:8888` 覆盖。
- **免重新打包改地址**：登录页底部或「我的 → 服务器设置」里直接填新地址（持久化到本机）。手机与电脑需在同一 Wi-Fi；Android 模拟器用 `http://10.0.2.2:8888`。
- 首次登录请先在「服务器设置」里确认地址，否则登录会提示网络错误。

### 3. 演示账号（仅启用 seed-demo.sql 时存在，身份证号均为虚构）

| 身份 | 账号 | 凭证 |
| --- | --- | --- |
| 管理员 | `admin` | 密码 `123456` |
| 学生 | 计算机2401 · 张明 | 身份证 `360101200901010011` |
| 学生 | 计算机2401 · 李欣 | 身份证 `360101200901010012` |
| 学生 | 数控2302 · 王浩 | 身份证 `360101200901010013` |
| 学生 | 数控2302 · 陈雨 | 身份证 `360101200901010014` |

正式上线前**不要**启用 seed-demo.sql；如已启用，执行 `backend/db/clear-demo.sql` 清理演示数据并删除演示账号。

## 上云适配（v1 已预留，未部署）

1. 项目根目录建 `.env`（`JWT_SECRET` 必填、`DB_PASSWORD`），执行 `docker compose up -d`：MySQL 8 首次启动自动执行 schema + migration + seed-admin，后端由 `DB_URL` 一行切换到 MySQL，应用侧 `SPRING_SQL_INIT_MODE=never`。
2. 所有环境差异只走环境变量：`DB_URL` / `DB_USERNAME` / `DB_PASSWORD` / `DB_DRIVER` / `JWT_SECRET` / `UPLOAD_PATH` / `CORS_ORIGINS`，代码零改动。
3. 文件存储：目前为本地磁盘（`UPLOAD_PATH`），已按接口抽象，后续可替换 OSS 实现；JWT secret 已外置且启动时校验长度。
4. **上云必须 HTTPS**（身份证号等身份信息传输）；后端限流/token 黑名单当前为内存实现，多实例部署需引入 Redis（单实例部署不受影响）。

## 隐私与安全

- 身份证号**只存 SHA-256 哈希**，数据库与日志均不出现明文；学生登录无需密码、无自由注册，人员范围由管理员每学期导入的花名册精确确定。
- 教师账号由管理员创建；`member.role=3`（指导教师）与社长权限完全等价。
- v1 **未接入微信 SDK**：代码预留 `WeChatAuthProvider` 抽象，微信开放平台移动应用审核通过拿到 AppID 后（v2）切换为微信授权登录并绑定真实姓名。
- v1 **未接通云知校**：请假数据当前由 APP 内置审批流提供，后端预留 `LeaveDataSource` 接口 + Mock 实现，取得校务平台接口凭证后实现 `YunzhixiaoLeaveDataSource` 配置切换即可。

## 已知限制（v1）

- APK 使用 debug 签名（v2 换正式签名）；部分手机需允许"未知来源安装"。
- 报表定时任务默认每天 02:00 生成上一周期快照，可在管理员端修改 cron 与周期语义（daily/weekly/monthly）。
- 后端单实例内存限流与黑名单；多实例需 Redis。
- 扫码依赖 ML Kit（mobile_scanner），已在 Android 9/12/15 目标范围内设计兼容。

## 测试与验收

- 后端：`cd backend && ./mvnw.cmd test`（149 个测试全绿，含考勤三方式、重复/过期/越权、请假不计缺勤、报表统计、花名册导入等集成测试）。
- APP：`cd flutter_app && flutter analyze`（0 error）。
- 完整验收清单与联调矩阵见主工作区 `docs/验收报告.md`。

## 致谢

- [ProphetSAMA/wsssfun-ClubManag](https://github.com/ProphetSAMA/wsssfun-ClubManag)（MIT）—— 后端与数据库基座
- [GSM-MSG/GCMS-Android](https://github.com/GSM-MSG/GCMS-Android)（MIT）—— APP 分层架构参考
- [AryaShah07/ClubVerse](https://github.com/AryaShah07/ClubVerse)（MIT）—— 多角色页面结构参考

---

MIT License © 2026 江西铜产业高级技工学校 社团管理软件项目组 · 详见 [LICENSE](LICENSE)
