package fun.wsss.web.attendance.controller;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import fun.wsss.web.attendance.entity.AttendanceSession;
import fun.wsss.web.attendance.mapper.AttendanceSessionMapper;
import fun.wsss.web.permission.service.PermissionService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.imageio.ImageIO;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * 考勤二维码（v1.8 新增）
 *
 * <p>网页管理端发起考勤后展示二维码，成员用手机客户端扫码即可签到。
 * 二维码内容与手机端完全一致：{@code attend://{qrToken}}。
 *
 * <p>二维码 token 由服务端用 HMAC(sessionId|expireEpoch) 签发，
 * 客户端扫码时带上 token，服务端验签 + 校验过期，因此二维码无法伪造。
 *
 * @author backend-dev（v1.8）
 */
@RestController
@RequestMapping("/api/attendance")
public class AttendanceQrCodeController {

    /** 二维码边长（像素） */
    private static final int SIZE = 320;

    /** 容错等级 M：约可容忍 15% 污损，够用且不必太大 */
    private static final ErrorCorrectionLevel LEVEL = ErrorCorrectionLevel.M;

    private final AttendanceSessionMapper sessionMapper;
    private final PermissionService permissionService;

    public AttendanceQrCodeController(AttendanceSessionMapper sessionMapper,
                                      PermissionService permissionService) {
        this.sessionMapper = sessionMapper;
        this.permissionService = permissionService;
    }

    /**
     * 生成场次二维码 PNG
     *
     * @param id     场次ID
     * @param userId 当前用户
     * @return PNG 图片
     */
    @GetMapping(value = "/session/{id}/qrcode", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> qrcode(@PathVariable("id") Long id,
                                         @RequestAttribute(value = "userId", required = false) Long userId) {
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        AttendanceSession session = sessionMapper.selectById(id);
        if (session == null || session.getQrToken() == null || session.getQrToken().isBlank()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        if (!permissionService.isAttendanceManager(userId, session.getTeamId())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        String content = "attend://" + session.getQrToken();
        try {
            byte[] png = render(content);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CACHE_CONTROL, "no-store")
                    .contentType(MediaType.IMAGE_PNG)
                    .body(png);
        } catch (WriterException | java.io.IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    private byte[] render(String content) throws WriterException, java.io.IOException {
        Map<EncodeHintType, Object> hints = new HashMap<>();
        hints.put(EncodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name());
        hints.put(EncodeHintType.ERROR_CORRECTION, LEVEL);
        hints.put(EncodeHintType.MARGIN, 1);
        BitMatrix matrix = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, SIZE, SIZE, hints);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(MatrixToImageWriter.toBufferedImage(matrix), "PNG", out);
        return out.toByteArray();
    }
}
