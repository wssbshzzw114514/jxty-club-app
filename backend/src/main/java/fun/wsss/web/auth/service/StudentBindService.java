package fun.wsss.web.auth.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.util.RosterUtils;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.entity.UserKindUtils;
import fun.wsss.web.user.service.UserService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;

/**
 * 学生账号绑定服务（v1.8 新增）
 *
 * <p><b>为什么改</b>：v1.3 的学生核验登录是「班级 + 姓名 + 身份证号」直接进，
 * 没有密码。好处是不用记密码，坏处是身份证号一旦泄露，别人就能登进你的号，
 * 也没法区分「本人操作」和「别人代登」。
 *
 * <p><b>v1.8 的方案</b>：把核验降级为「一次性绑定」，
 * <ol>
 *   <li>首次：提交班级 + 姓名 + 身份证号 + 手机号 + 自设密码 →
 *       服务端用花名册核对三项信息（证明持有本人身份信息），核对通过才建号并写入手机号与密码；</li>
 *   <li>日常：用手机号 + 独立密码登录，账号与手机号一一对应，密码只自己知道；</li>
 *   <li>账号被锁或忘记密码：仍可用身份证号核验重新绑定（需要知道身份证号）。</li>
 * </ol>
 * 同学期同班级同姓名在花名册里唯一，配合身份证号哈希匹配，冒名顶替的成功率极低。
 *
 * <p>另外所有由后台直接建号的学生账号都标 {@code mustChangePwd = 1}，
 * 第一次登录必须改密码，避免「全校统一默认密码」被互相猜中。
 *
 * @author backend-dev（v1.8）
 */
@Service
public class StudentBindService {

    /** 密码最短长度 */
    public static final int MIN_PASSWORD_LENGTH = 8;

    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final StudentRosterMapper studentRosterMapper;
    private final fun.wsss.web.roster.service.StudentAccountService studentAccountService;

    public StudentBindService(UserService userService,
                              PasswordEncoder passwordEncoder,
                              StudentRosterMapper studentRosterMapper,
                              fun.wsss.web.roster.service.StudentAccountService studentAccountService) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.studentRosterMapper = studentRosterMapper;
        this.studentAccountService = studentAccountService;
    }

    /**
     * 校验手机号格式：中国大陆 11 位手机号
     */
    public static boolean isValidPhone(String phone) {
        return phone != null && phone.matches("^1[3-9]\\d{9}$");
    }

    /**
     * 校验密码强度：至少 8 位，且不能是纯数字或纯字母（太容易被猜）
     */
    public static String checkPassword(String password) {
        if (password == null || password.isBlank()) {
            return "请设置密码";
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            return "密码至少 " + MIN_PASSWORD_LENGTH + " 位";
        }
        if (password.length() > 32) {
            return "密码不能超过 32 位";
        }
        boolean allDigits = password.chars().allMatch(Character::isDigit);
        boolean allLetters = password.chars().allMatch(Character::isLetter);
        if (allDigits || allLetters) {
            return "密码需同时包含字母和数字";
        }
        return null;
    }

    /**
     * 按花名册核对身份信息
     *
     * @param className 班级
     * @param realName  姓名
     * @param idCard    身份证号
     * @return 匹配到的花名册行；不匹配返回 null
     */
    public StudentRoster verifyIdentity(String className, String realName, String idCard) {
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.lambda()
                .eq(StudentRoster::getClassName, className)
                .eq(StudentRoster::getRealName, realName)
                .eq(StudentRoster::getIdCardHash, RosterUtils.hashIdCard(idCard))
                .eq(StudentRoster::getStatus, 1)
                .orderByDesc(StudentRoster::getSemester)
                .last("LIMIT 1");
        return studentRosterMapper.selectOne(query);
    }

    /**
     * 查手机号是否已被别的账号占用
     *
     * @param phone    手机号
     * @param exceptId 排除的账号 ID（改绑自己时传自己）
     * @return 占用该手机号的账号；未被占用返回 null
     */
    public User findAccountByPhone(String phone, Long exceptId) {
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda()
                .eq(User::getPhone, phone)
                .ne(exceptId != null, User::getUserId, exceptId)
                .last("LIMIT 1");
        return userService.getOne(query);
    }

    /**
     * 绑定（或重新绑定）学生账号：写入手机号与自设密码
     *
     * @param roster   已核对身份的花名册行
     * @param phone    手机号
     * @param password 自设密码
     * @return 绑定后的账号
     */
    public User bind(StudentRoster roster, String phone, String password) {
        User user = ensureAccount(roster);
        // v2.1.2 S-10：禁用账号绝不落库新密码/手机号
        if (user.getStatus() != null && user.getStatus() == 0) {
            return user;
        }
        user.setPhone(phone);
        user.setPassword(passwordEncoder.encode(password));
        user.setBindStatus(1);
        user.setMustChangePwd(0);
        user.setNickname(roster.getRealName());
        user.setRosterId(roster.getId());
        // v1.8：绑定过程不允许把学生账号提权成管理员
        user.setIsAdmin(0);
        user.setIsSuper(0);
        userService.updateById(user);
        return user;
    }

    /**
     * 取（或创建）学生账号
     *
     * <p>账号名固定 {@code stu_{rosterId}}，与历史约定一致：
     * 学生先登录、还是被管理员从花名册拉进社团，用的都是同一个账号。
     *
     * <p>建号与「提权纠正」都委托 {@link StudentAccountService}，
     * 保证两条路径不会各自实现一套规则（v1.8 安全约束：花名册学生永远是学生身份）。
     */
    public User ensureAccount(StudentRoster roster) {
        return studentAccountService.ensureAccount(roster);
    }

    /**
     * 后台直接给花名册学生建号（管理员在社团里加成员时用）
     *
     * <p>这类账号没有学生自设的密码，标 {@code mustChangePwd = 1}：
     * 管理员重置成统一初始密码后，学生首次登录必须自行修改。
     *
     * @param roster  花名册行
     * @param defaultPassword 管理员设定的初始密码（可为空，则生成随机密码）
     * @return 对应账号
     */
    public User ensureManagedAccount(StudentRoster roster, String defaultPassword) {
        User user = ensureAccount(roster);
        if (defaultPassword != null && !defaultPassword.isBlank()) {
            user.setPassword(passwordEncoder.encode(defaultPassword));
            user.setMustChangePwd(1);
            user.setBindStatus(roster.getPhone() != null && !roster.getPhone().isBlank() ? 1 : 0);
            userService.updateById(user);
        }
        return user;
    }

    /**
     * 学生是否已完成绑定（可用于前端提示"去设置密码"）
     */
    public boolean isBound(User user) {
        return user != null && user.getBindStatus() != null && user.getBindStatus() == 1;
    }

    /**
     * 列出所有已完成绑定、且带手机号的学生账号（供管理员重置密码时定位）
     */
    public List<User> listBoundStudents() {
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda()
                .eq(User::getUserKind, UserKindUtils.KIND_STUDENT)
                .eq(User::getBindStatus, 1)
                .isNotNull(User::getPhone);
        return userService.list(query);
    }

    /**
     * 清除账号的「强制改密」标记（改密成功后调用）
     */
    public void clearMustChangePwd(Long userId) {
        UpdateWrapper<User> update = new UpdateWrapper<>();
        update.lambda().eq(User::getUserId, userId).set(User::getMustChangePwd, 0);
        userService.update(update);
    }
}
