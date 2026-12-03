package fun.wsss.config.jackson;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.List;

/**
 * 宽松日期反序列化器
 *
 * <p>后台与客户端传上来的时间字符串格式并不统一（内置 WebUI 传
 * {@code yyyy-MM-dd HH:mm:ss}，APP 传 {@code yyyy-MM-dd} 或 ISO 串），
 * 而实体的 {@code @JsonFormat} 只认一种格式，不匹配时直接抛 400/500。
 * 这里按常见格式依次尝试，全部失败才返回 null（不阻断其它字段写入）。
 *
 * <p>输出格式仍由实体上的 {@code @JsonFormat} 决定，不受本类影响。
 *
 * @author backend-dev（jxty-club-app v1.6）
 */
public class LenientDateDeserializer extends JsonDeserializer<Date> {

    private static final ZoneId ZONE = ZoneId.of("GMT+8");

    /** 日期时间格式（按优先级） */
    private static final List<DateTimeFormatter> DATE_TIME_FORMATS = List.of(
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss")
    );

    /** 纯日期格式 */
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd")
    );

    @Override
    public Date deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        String text = parser.getValueAsString();
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.trim();
        for (DateTimeFormatter formatter : DATE_TIME_FORMATS) {
            try {
                return Date.from(LocalDateTime.parse(value, formatter).atZone(ZONE).toInstant());
            } catch (RuntimeException ignore) {
                // 尝试下一种格式
            }
        }
        for (DateTimeFormatter formatter : DATE_FORMATS) {
            try {
                return Date.from(LocalDate.parse(value, formatter).atStartOfDay(ZONE).toInstant());
            } catch (RuntimeException ignore) {
                // 尝试下一种格式
            }
        }
        try {
            // ISO-8601 带时区，如 2026-12-03T10:00:00.000+08:00
            return Date.from(java.time.OffsetDateTime.parse(value).toInstant());
        } catch (RuntimeException ignore) {
            return null;
        }
    }
}
