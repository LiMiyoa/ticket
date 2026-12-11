package com.campus.ticket.user.config;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.ticket.common.security.RoleEnum;
import com.campus.ticket.user.entity.SysUser;
import com.campus.ticket.user.mapper.SysUserMapper;
import com.campus.ticket.user.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 演示账号初始化。仅在 ticket.demo-data.enabled=true 且账号不存在时创建。
 * 密码由环境变量 DEMO_PASSWORD 决定（.env.example 模板默认为 123456）。
 * <pre>
 * admin/&lt;DEMO_PASSWORD&gt;     ADMIN + ORGANIZER + CHECKER
 * organizer/&lt;DEMO_PASSWORD&gt; ORGANIZER
 * checker/&lt;DEMO_PASSWORD&gt;   CHECKER
 * student/&lt;DEMO_PASSWORD&gt;   VIEWER
 * </pre>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DemoAccountInitializer implements ApplicationRunner {

    private final SysUserMapper userMapper;
    private final UserService userService;
    private final PasswordEncoder passwordEncoder;

    @Value("${ticket.demo-data.enabled:true}")
    private boolean enabled;

    @Value("${ticket.demo-data.password:}")
    private String defaultPassword;

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        Map<String, String[]> accounts = new LinkedHashMap<>();
        accounts.put("admin", new String[]{"平台管理员", RoleEnum.ADMIN.getCode(), RoleEnum.ORGANIZER.getCode(), RoleEnum.CHECKER.getCode()});
        accounts.put("organizer", new String[]{"校学生会", RoleEnum.ORGANIZER.getCode()});
        accounts.put("checker", new String[]{"检票员小李", RoleEnum.CHECKER.getCode()});
        accounts.put("student", new String[]{"张同学", RoleEnum.VIEWER.getCode()});

        accounts.forEach((username, meta) -> {
            Long exists = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, username));
            if (exists != null && exists > 0) {
                return;
            }
            SysUser user = new SysUser();
            user.setUsername(username);
            user.setPassword(passwordEncoder.encode(defaultPassword));
            user.setNickname(meta[0]);
            user.setRealName(meta[0]);
            user.setStudentNo("2021" + String.format("%06d", Math.abs(username.hashCode()) % 1000000));
            user.setCertStatus(2);
            user.setStatus(1);
            userMapper.insert(user);
            userService.grantRole(user.getId(), RoleEnum.VIEWER.getCode());
            for (int i = 1; i < meta.length; i++) {
                userService.grantRole(user.getId(), meta[i]);
            }
            log.info("初始化演示账号: {} / {}，角色: VIEWER+{}", username, defaultPassword,
                    String.join(",", java.util.Arrays.copyOfRange(meta, 1, meta.length)));
        });
    }
}
