package com.campus.ticket.user.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.ticket.common.api.PageResult;
import com.campus.ticket.common.api.ResultCode;
import com.campus.ticket.common.exception.BizException;
import com.campus.ticket.common.jwt.JwtUtil;
import com.campus.ticket.common.security.LoginUser;
import com.campus.ticket.common.security.RoleEnum;
import com.campus.ticket.common.security.UserContext;
import com.campus.ticket.user.client.WxApiClient;
import com.campus.ticket.user.dto.CertifyRequest;
import com.campus.ticket.user.dto.LoginVO;
import com.campus.ticket.user.dto.UserVO;
import com.campus.ticket.user.dto.WxLoginRequest;
import com.campus.ticket.user.entity.SysUser;
import com.campus.ticket.user.entity.SysUserRole;
import com.campus.ticket.user.mapper.SysUserMapper;
import com.campus.ticket.user.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private static final String ROLE_CACHE_PREFIX = "user:roles:";
    private static final Duration ROLE_CACHE_TTL = Duration.ofMinutes(30);

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final JwtUtil jwtUtil;
    private final PasswordEncoder passwordEncoder;
    private final WxApiClient wxApiClient;
    private final StringRedisTemplate redisTemplate;

    /* ==================== 登录 ==================== */

    @Transactional(rollbackFor = Exception.class)
    public LoginVO loginByWx(WxLoginRequest request) {
        String openId = wxApiClient.code2OpenId(request.getCode());
        if (!StringUtils.hasText(openId)) {
            throw new BizException(ResultCode.UNAUTHORIZED, "微信登录失败，请重试");
        }
        SysUser user = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getOpenId, openId));
        if (user == null) {
            user = new SysUser();
            user.setOpenId(openId);
            user.setNickname(StringUtils.hasText(request.getNickname())
                    ? request.getNickname()
                    : "微信用户" + openId.substring(Math.max(0, openId.length() - 4)));
            user.setAvatar(request.getAvatar());
            user.setCertStatus(0);
            user.setStatus(1);
            userMapper.insert(user);
            grantRole(user.getId(), RoleEnum.VIEWER.getCode());
            log.info("微信新用户注册成功，userId={}", user.getId());
        }
        assertEnabled(user);
        return buildLogin(user);
    }

    public LoginVO loginByAccount(String username, String password) {
        SysUser user = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, username));
        if (user == null || !StringUtils.hasText(user.getPassword())
                || !passwordEncoder.matches(password, user.getPassword())) {
            throw new BizException(ResultCode.PASSWORD_ERROR);
        }
        assertEnabled(user);
        return buildLogin(user);
    }

    private void assertEnabled(SysUser user) {
        if (user.getStatus() != null && user.getStatus() == 0) {
            throw new BizException(ResultCode.USER_DISABLED);
        }
    }

    private LoginVO buildLogin(SysUser user) {
        List<String> roles = roles(user.getId());
        String token = jwtUtil.generate(user.getId(), user.getUsername(), user.getNickname(), roles);
        UserVO vo = toVO(user, roles);
        return new LoginVO(token, jwtUtil.getExpireSeconds(), vo);
    }

    /* ==================== 用户信息 ==================== */

    public UserVO currentUser() {
        LoginUser loginUser = UserContext.getRequired();
        SysUser user = userMapper.selectById(loginUser.getUserId());
        if (user == null) {
            throw new BizException(ResultCode.USER_NOT_FOUND);
        }
        return toVO(user, roles(user.getId()));
    }

    public UserVO getUser(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ResultCode.USER_NOT_FOUND);
        }
        return toVO(user, roles(userId));
    }

    /* ==================== 实名认证 ==================== */

    @Transactional(rollbackFor = Exception.class)
    public void certify(CertifyRequest request) {
        Long userId = UserContext.userId();
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ResultCode.USER_NOT_FOUND);
        }
        if (user.getCertStatus() != null && user.getCertStatus() == 2) {
            throw new BizException(ResultCode.BIZ_ERROR, "已完成实名认证，无需重复提交");
        }
        if (user.getCertStatus() != null && user.getCertStatus() == 1) {
            throw new BizException(ResultCode.CERT_PENDING);
        }
        user.setRealName(request.getRealName());
        user.setStudentNo(request.getStudentNo());
        user.setPhone(request.getPhone());
        user.setCertStatus(1);
        user.setCertRemark(null);
        userMapper.updateById(user);
    }

    public PageResult<UserVO> pageCertify(long page, long size) {
        Page<SysUser> result = userMapper.selectPage(new Page<>(page, size),
                Wrappers.<SysUser>lambdaQuery()
                        .eq(SysUser::getCertStatus, 1)
                        .orderByAsc(SysUser::getUpdateTime));
        List<UserVO> records = result.getRecords().stream()
                .map(u -> toVO(u, roles(u.getId())))
                .collect(Collectors.toList());
        return PageResult.of(result.getTotal(), page, size, records);
    }

    @Transactional(rollbackFor = Exception.class)
    public void auditCertify(Long userId, boolean pass, String remark) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ResultCode.USER_NOT_FOUND);
        }
        if (user.getCertStatus() == null || user.getCertStatus() != 1) {
            throw new BizException(ResultCode.CERT_AUDIT_STATE_ERROR);
        }
        user.setCertStatus(pass ? 2 : 3);
        user.setCertRemark(pass ? null : (StringUtils.hasText(remark) ? remark : "信息有误，请重新提交"));
        userMapper.updateById(user);
    }

    /* ==================== 角色 ==================== */

    @Transactional(rollbackFor = Exception.class)
    public void grantRole(Long userId, String roleCode) {
        RoleEnum role = RoleEnum.of(roleCode);
        if (role == null) {
            throw new BizException(ResultCode.PARAM_ERROR, "角色不存在：" + roleCode);
        }
        Long count = userRoleMapper.selectCount(Wrappers.<SysUserRole>lambdaQuery()
                .eq(SysUserRole::getUserId, userId)
                .eq(SysUserRole::getRoleCode, role.getCode()));
        if (count != null && count > 0) {
            return;
        }
        userRoleMapper.insert(new SysUserRole(null, userId, role.getCode()));
        evictRoleCache(userId);
    }

    public List<String> roles(Long userId) {
        String cacheKey = ROLE_CACHE_PREFIX + userId;
        try {
            String cached = redisTemplate.opsForValue().get(cacheKey);
            if (StringUtils.hasText(cached)) {
                return new ArrayList<>(List.of(cached.split(",")));
            }
        } catch (Exception e) {
            log.warn("读取角色缓存失败，降级查库: {}", e.getMessage());
        }

        List<SysUserRole> list = userRoleMapper.selectList(
                Wrappers.<SysUserRole>lambdaQuery().eq(SysUserRole::getUserId, userId));
        List<String> roles = list.stream().map(SysUserRole::getRoleCode).distinct().collect(Collectors.toList());
        if (roles.isEmpty()) {
            roles.add(RoleEnum.VIEWER.getCode());
        }
        try {
            redisTemplate.opsForValue().set(cacheKey, String.join(",", roles), ROLE_CACHE_TTL);
        } catch (Exception e) {
            log.warn("写入角色缓存失败: {}", e.getMessage());
        }
        return new ArrayList<>(roles);
    }

    private void evictRoleCache(Long userId) {
        try {
            redisTemplate.delete(ROLE_CACHE_PREFIX + userId);
        } catch (Exception e) {
            log.warn("清除角色缓存失败: {}", e.getMessage());
        }
    }

    /* ==================== 工具 ==================== */

    private UserVO toVO(SysUser user, List<String> roles) {
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setNickname(user.getNickname());
        vo.setAvatar(user.getAvatar());
        vo.setRealName(user.getRealName());
        vo.setStudentNo(user.getStudentNo());
        vo.setPhone(user.getPhone());
        vo.setCertStatus(user.getCertStatus());
        vo.setStatus(user.getStatus());
        vo.setCertRemark(user.getCertRemark());
        vo.setRoles(roles);
        return vo;
    }
}
