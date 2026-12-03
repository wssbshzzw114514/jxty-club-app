package fun.wsss.web.webui.controller;

import fun.wsss.config.webui.LanAddressService;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * WebUI 公开信息接口。
 *
 * <p>不需要登录，WebUI 在未登录状态下也要能把客户端连接地址显示出来。</p>
 */
@RestController
@RequestMapping("/api/webui")
public class WebUiController {

    private final LanAddressService lanAddressService;

    public WebUiController(LanAddressService lanAddressService) {
        this.lanAddressService = lanAddressService;
    }

    /** 当前服务可被访问的 IP、端口、WebUI 地址与公网配置。 */
    @GetMapping("/access-info")
    public ResultVo accessInfo(HttpServletRequest request) {
        return ResultUtils.success("查询成功", lanAddressService.accessInfo(request));
    }
}
