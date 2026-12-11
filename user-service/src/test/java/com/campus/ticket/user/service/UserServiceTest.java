package com.campus.ticket.user.service;

import com.campus.ticket.common.api.ResultCode;
import com.campus.ticket.common.exception.BizException;
import com.campus.ticket.common.jwt.JwtUtil;
import com.campus.ticket.common.security.LoginUser;
import com.campus.ticket.common.security.UserContext;
import com.campus.ticket.user.client.WxApiClient;
import com.campus.ticket.user.dto.CertifyRequest;
import com.campus.ticket.user.dto.LoginVO;
import com.campus.ticket.user.dto.WxLoginRequest;
import com.campus.ticket.user.entity.SysUser;
import com.campus.ticket.user.entity.SysUserRole;
import com.campus.ticket.user.mapper.SysUserMapper;
import com.campus.ticket.user.mapper.SysUserRoleMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserService 登录与角色")
class UserServiceTest {

    @Mock
    private SysUserMapper userMapper;
    @Mock
    private SysUserRoleMapper userRoleMapper;
    @Mock
    private WxApiClient wxApiClient;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOps;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private UserService userService;
    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil("campus-ticket-platform-jwt-secret-key-for-unit-test-2025", 604800, "campus-ticket-platform");
        userService = new UserService(userMapper, userRoleMapper, jwtUtil, passwordEncoder, wxApiClient, redisTemplate);
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    private SysUser user(long id, String username, int status) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setNickname("张同学");
        user.setPassword(passwordEncoder.encode("123456"));
        user.setStatus(status);
        user.setCertStatus(0);
        return user;
    }

    @Test
    @DisplayName("账号密码正确时签发可解析的 JWT，并返回角色列表")
    void loginByAccountIssuesToken() {
        SysUser user = user(1L, "student", 1);
        when(userMapper.selectOne(any())).thenReturn(user);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("user:roles:1")).thenReturn(null);
        when(userRoleMapper.selectList(any())).thenReturn(List.of(
                new SysUserRole(1L, 1L, "VIEWER"), new SysUserRole(2L, 1L, "CHECKER")));

        LoginVO login = userService.loginByAccount("student", "123456");

        assertThat(login.getToken()).isNotBlank();
        LoginUser parsed = jwtUtil.parse(login.getToken());
        assertThat(parsed.getUserId()).isEqualTo(1L);
        assertThat(parsed.getRoles()).containsExactly("VIEWER", "CHECKER");
        assertThat(login.getUser().getRoles()).containsExactly("VIEWER", "CHECKER");
        verify(valueOps).set(eqKey(), anyString(), any(java.time.Duration.class));
    }

    private static String eqKey() {
        return org.mockito.ArgumentMatchers.eq("user:roles:1");
    }

    @Test
    @DisplayName("密码错误返回 1002，不签发 token")
    void loginRejectsWrongPassword() {
        when(userMapper.selectOne(any())).thenReturn(user(1L, "student", 1));

        assertThatThrownBy(() -> userService.loginByAccount("student", "bad-password"))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.PASSWORD_ERROR.getCode());
    }

    @Test
    @DisplayName("禁用账号即使密码正确也不能登录（1003）")
    void loginRejectsDisabledUser() {
        when(userMapper.selectOne(any())).thenReturn(user(1L, "student", 0));

        assertThatThrownBy(() -> userService.loginByAccount("student", "123456"))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.USER_DISABLED.getCode());
    }

    @Test
    @DisplayName("微信 code 首次登录自动注册并授予 VIEWER")
    void wxLoginRegistersNewUser() {
        when(wxApiClient.code2OpenId("mock-code")).thenReturn("openid-1234");
        when(userMapper.selectOne(any())).thenReturn(null);
        when(userMapper.insert(any(SysUser.class))).thenAnswer(invocation -> {
            SysUser saved = invocation.getArgument(0);
            saved.setId(9L);
            return 1;
        });
        when(userRoleMapper.selectCount(any())).thenReturn(0L);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("user:roles:9")).thenReturn(null);
        when(userRoleMapper.selectList(any())).thenReturn(List.of(new SysUserRole(1L, 9L, "VIEWER")));

        WxLoginRequest request = new WxLoginRequest();
        request.setCode("mock-code");
        request.setNickname("微信同学");
        LoginVO login = userService.loginByWx(request);

        assertThat(login.getToken()).isNotBlank();
        ArgumentCaptor<SysUserRole> role = ArgumentCaptor.forClass(SysUserRole.class);
        verify(userRoleMapper).insert(role.capture());
        assertThat(role.getValue().getRoleCode()).isEqualTo("VIEWER");
        assertThat(role.getValue().getUserId()).isEqualTo(9L);
    }

    @Test
    @DisplayName("微信接口拿不到 openid 时登录失败（401）")
    void wxLoginFailsWithoutOpenId() {
        when(wxApiClient.code2OpenId("bad")).thenReturn(null);

        WxLoginRequest request = new WxLoginRequest();
        request.setCode("bad");

        assertThatThrownBy(() -> userService.loginByWx(request))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.UNAUTHORIZED.getCode());
    }

    @Test
    @DisplayName("角色缓存命中时不再查库")
    void rolesUseCache() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("user:roles:1")).thenReturn("VIEWER,ORGANIZER");

        assertThat(userService.roles(1L)).containsExactly("VIEWER", "ORGANIZER");
        verify(userRoleMapper, never()).selectList(any());
    }

    @Test
    @DisplayName("Redis 异常时角色查询自动降级到数据库，并补默认 VIEWER")
    void rolesFallbackToDatabase() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(anyString())).thenThrow(new org.springframework.data.redis.RedisConnectionFailureException("down"));
        when(userRoleMapper.selectList(any())).thenReturn(List.of());

        assertThat(userService.roles(2L)).containsExactly("VIEWER");
    }

    @Test
    @DisplayName("授予未知角色返回参数错误，不产生脏数据")
    void grantRoleRejectsUnknownRole() {
        assertThatThrownBy(() -> userService.grantRole(1L, "SUPER_ADMIN"))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.PARAM_ERROR.getCode());
        verify(userRoleMapper, never()).insert(any(SysUserRole.class));
    }

    @Test
    @DisplayName("重复授予同一角色幂等，不再插入")
    void grantRoleIsIdempotent() {
        when(userRoleMapper.selectCount(any())).thenReturn(1L);

        userService.grantRole(1L, "CHECKER");

        verify(userRoleMapper, never()).insert(any(SysUserRole.class));
    }

    @Test
    @DisplayName("已认证用户不能重复提交实名认证（业务异常）")
    void certifyRejectsAlreadyVerified() {
        UserContext.set(new LoginUser(1L, "student", "张同学", List.of("VIEWER")));
        SysUser user = user(1L, "student", 1);
        user.setCertStatus(2);
        when(userMapper.selectById(1L)).thenReturn(user);

        CertifyRequest request = new CertifyRequest();
        request.setRealName("张三");
        request.setStudentNo("2021001");
        request.setPhone("13800000000");

        assertThatThrownBy(() -> userService.certify(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已完成实名认证");
    }

    @Test
    @DisplayName("提交实名认证后状态变为待审核（1）")
    void certifyMovesToPending() {
        UserContext.set(new LoginUser(1L, "student", "张同学", List.of("VIEWER")));
        SysUser user = user(1L, "student", 1);
        user.setCertStatus(0);
        when(userMapper.selectById(1L)).thenReturn(user);
        when(userMapper.updateById(any(SysUser.class))).thenReturn(1);

        CertifyRequest request = new CertifyRequest();
        request.setRealName("张三");
        request.setStudentNo("2021001");
        request.setPhone("13800000000");

        userService.certify(request);

        assertThat(user.getCertStatus()).isEqualTo(1);
        assertThat(user.getRealName()).isEqualTo("张三");
        verify(userMapper).updateById(user);
    }
}
