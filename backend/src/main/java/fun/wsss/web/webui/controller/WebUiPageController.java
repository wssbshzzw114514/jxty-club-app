package fun.wsss.web.webui.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** WebUI 入口别名；正式页面为 static/index.html。 */
@Controller
public class WebUiPageController {

    @GetMapping({"/", "/webui", "/webui/"})
    public String webUi() {
        return "redirect:/index.html";
    }
}
