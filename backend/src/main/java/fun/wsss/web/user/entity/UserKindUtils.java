package fun.wsss.web.user.entity;

/**
 * 用户类型工具
 *
 * <p>user_kind：0-学生 1-教师 2-管理员。存量数据没有该字段（或为默认值 0）时，
 * 按 is_admin 兼容推断：管理员视为 2，其余视为 0，保证老库升级后登录返回结构不变。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
public final class UserKindUtils {

    public static final int KIND_STUDENT = 0;
    public static final int KIND_TEACHER = 1;
    public static final int KIND_ADMIN = 2;

    private UserKindUtils() {
    }

    /**
     * 推断用户类型（含存量兼容逻辑）
     *
     * @param user 用户实体（可为 null）
     * @return 用户类型
     */
    public static int resolve(User user) {
        if (user == null) {
            return KIND_STUDENT;
        }
        Integer kind = user.getUserKind();
        if (kind != null && (kind == KIND_TEACHER || kind == KIND_ADMIN)) {
            return kind;
        }
        boolean admin = user.getIsAdmin() != null && user.getIsAdmin() == 1;
        return admin ? KIND_ADMIN : KIND_STUDENT;
    }
}
