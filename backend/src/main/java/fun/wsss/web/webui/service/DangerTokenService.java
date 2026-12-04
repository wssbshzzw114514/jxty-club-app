package fun.wsss.web.webui.service;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 高危操作一次性确认令牌（v1.8 新增）
 *
 * <p>「重置服务器」「导入数据」这类操作光靠弹窗确认不够 —— 管理员可能误点，
 * 或者浏览器被 CSRF 诱导发出请求。这里加一层「服务端签发的一次性令牌」：
 *
 * <ol>
 *   <li>客户端先调 {@code POST /api/user/verify-password} 校验当前管理员密码；</li>
 *   <li>校验通过后调 {@code POST /api/webui/danger-token}，传明确的动作名
 *       （如 {@code reset-data}）与服务端约定的确认口令，服务端签发一个
 *       60 秒有效、只能用一次的随机令牌；</li>
 *   <li>真正执行重置/导入时，必须带上这个令牌，服务端核对动作名与有效期。</li>
 * </ol>
 *
 * <p>这样即使请求被伪造，没有当前管理员的正确密码也无法拿到令牌。
 * 令牌用完即焚，60 秒后过期，避免「拿到一个令牌长期挂着」。
 *
 * @author backend-dev（v1.8）
 */
@Component
public class DangerTokenService {

    /** 令牌有效期（秒） */
    private static final long TTL_SECONDS = 60L;

    /** 允许的高危动作 */
    public static final String ACTION_RESET_DATA = "reset-data";
    public static final String ACTION_IMPORT_DATA = "import-data";
    public static final String ACTION_DELETE_TEAM = "delete-team";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";

    private final Map<String, Entry> tokens = new ConcurrentHashMap<>();

    private static final class Entry {
        final String action;
        final Long userId;
        final long expiresAt;

        Entry(String action, Long userId, long expiresAt) {
            this.action = action;
            this.userId = userId;
            this.expiresAt = expiresAt;
        }
    }

    /**
     * 签发一次性令牌
     *
     * @param action 动作名
     * @param userId 发起人
     * @return 令牌字符串
     */
    public String issue(String action, Long userId) {
        cleanup();
        StringBuilder sb = new StringBuilder(32);
        for (int i = 0; i < 32; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        String token = sb.toString();
        tokens.put(token, new Entry(action, userId,
                System.currentTimeMillis() + TTL_SECONDS * 1000L));
        return token;
    }

    /**
     * 校验并消费令牌：核对动作与发起人，成功后立即作废
     *
     * @param token  令牌
     * @param action 期望的动作
     * @param userId 发起人
     * @return true-校验通过；false-无效或已过期
     */
    public boolean consume(String token, String action, Long userId) {
        if (token == null || token.isBlank()) {
            return false;
        }
        Entry entry = tokens.remove(token);
        if (entry == null) {
            return false;
        }
        if (entry.expiresAt < System.currentTimeMillis()) {
            return false;
        }
        if (!entry.action.equals(action)) {
            return false;
        }
        return entry.userId == null || entry.userId.equals(userId);
    }

    /** 清理过期令牌 */
    private void cleanup() {
        long now = System.currentTimeMillis();
        tokens.entrySet().removeIf(e -> e.getValue().expiresAt < now);
    }

    /** 当前有效令牌数（测试用） */
    public int size() {
        cleanup();
        return tokens.size();
    }
}
