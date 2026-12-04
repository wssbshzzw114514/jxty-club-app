package fun.wsss.web.roster.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;

/**
 * 花名册工具：身份证哈希、当前学年学期
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
public final class RosterUtils {

    private RosterUtils() {
    }

    /**
     * 身份证号 SHA-256 哈希（hex）。入库与查询都用哈希，任何日志严禁打印原始身份证号。
     *
     * @param idCard 原始身份证号
     * @return 64 位小写 hex
     */
    public static String hashIdCard(String idCard) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(idCard.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    /**
     * 当前学年学期，如 2026-2027-1（第一学期）/ 2026-2027-2（第二学期）
     *
     * <p>9 月至次年 1 月为第一学期，2 月至 8 月为第二学期。
     *
     * @return 学期字符串
     */
    public static String currentSemester() {
        return semesterOf(LocalDate.now());
    }

    /**
     * 当前招生年级标签，如 26级
     *
     * <p>v1.10 起花名册用「年级」（23级/24级/25级）代替学年学期：
     * 9 月及以后按当年入学，1-8 月仍算上一年入学的新生。
     *
     * @return 年级标签
     */
    public static String currentGrade() {
        LocalDate now = LocalDate.now();
        int year = now.getYear();
        if (now.getMonthValue() < 9) {
            year = year - 1;
        }
        int tail = year % 100;
        return (tail < 10 ? "0" + tail : String.valueOf(tail)) + "级";
    }

    /**
     * 按日期计算学年学期
     *
     * @param date 日期
     * @return 学期字符串
     */
    public static String semesterOf(LocalDate date) {
        int year = date.getYear();
        int month = date.getMonthValue();
        if (month >= 9) {
            return year + "-" + (year + 1) + "-1";
        }
        if (month >= 2) {
            return (year - 1) + "-" + year + "-2";
        }
        return (year - 1) + "-" + year + "-1";
    }
}
