package com.inkforge.common.admin;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.common.api.R;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 本地演示维护端点：清空创作记录，回到初始状态。
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final DemoResetService demoResetService;

    @PostMapping("/reset-demo")
    public R<Void> resetDemo(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        if (!"127.0.0.1".equals(remote) && !"::1".equals(remote)
                && !"0:0:0:0:0:0:0:1".equals(remote)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "仅允许本机重置");
        }
        demoResetService.reset();
        return R.ok();
    }
}