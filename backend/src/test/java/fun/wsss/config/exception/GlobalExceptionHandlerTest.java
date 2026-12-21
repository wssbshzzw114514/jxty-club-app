package fun.wsss.config.exception;

import fun.wsss.utils.ResultVo;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 异常响应不应该把内部细节回传给客户端。
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void internalErrorDoesNotLeakExceptionMessage() {
        org.springframework.mock.web.MockHttpServletRequest request =
                new org.springframework.mock.web.MockHttpServletRequest("GET", "/api/team/list");
        ResultVo vo = handler.handleException(
                new IllegalStateException("Access denied for user 'root'@'localhost' using password: YES"), request);

        assertThat(vo.getMsg()).isEqualTo("服务器处理失败，请稍后重试；若持续失败请联系管理员");
        assertThat(vo.getMsg()).doesNotContain("root").doesNotContain("password");
        // 内部细节只进审计摘要与服务端日志，不返回给客户端
        assertThat(String.valueOf(request.getAttribute("auditErrorDetail")))
                .contains("IllegalStateException").contains("root");
    }

    @Test
    void businessMessageIsStillReturned() {
        ResultVo vo = handler.handleIllegalArgument(new IllegalArgumentException("用户名不能为空"));

        assertThat(vo.getMsg()).isEqualTo("用户名不能为空");
    }
}
