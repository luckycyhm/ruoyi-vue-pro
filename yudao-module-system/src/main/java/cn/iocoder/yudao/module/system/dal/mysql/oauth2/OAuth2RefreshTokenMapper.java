package cn.iocoder.yudao.module.system.dal.mysql.oauth2;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.system.dal.dataobject.oauth2.OAuth2RefreshTokenDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

@Mapper
public interface OAuth2RefreshTokenMapper extends BaseMapperX<OAuth2RefreshTokenDO> {

    default int deleteByRefreshToken(String refreshToken) {
        return delete(new LambdaQueryWrapperX<OAuth2RefreshTokenDO>()
                .eq(OAuth2RefreshTokenDO::getRefreshToken, refreshToken));
    }

    @TenantIgnore // 获取 token 的时候，需要忽略租户编号。原因是：一些场景下，可能不会传递 tenant-id 请求头，例如说文件上传、积木报表等等
    default OAuth2RefreshTokenDO selectByRefreshToken(String refreshToken) {
        return selectOne(OAuth2RefreshTokenDO::getRefreshToken, refreshToken);
    }

    default OAuth2RefreshTokenDO lockSession(String refreshToken, Long tenantId, Long userId,
                                             Integer userType, String clientId) {
        return selectOneForUpdate(new LambdaQueryWrapperX<OAuth2RefreshTokenDO>()
                .eq(OAuth2RefreshTokenDO::getRefreshToken, refreshToken)
                .eq(OAuth2RefreshTokenDO::getTenantId, tenantId)
                .eq(OAuth2RefreshTokenDO::getUserId, userId)
                .eq(OAuth2RefreshTokenDO::getUserType, userType)
                .eq(OAuth2RefreshTokenDO::getClientId, clientId));
    }

    // 调用方已锁定原会话，只顺延有效期，保留登录起点和授权范围。
    default int extendSession(OAuth2RefreshTokenDO locked, LocalDateTime now, LocalDateTime expiresTime) {
        return update(null, new LambdaUpdateWrapper<OAuth2RefreshTokenDO>()
                .set(OAuth2RefreshTokenDO::getExpiresTime, expiresTime)
                .eq(OAuth2RefreshTokenDO::getId, locked.getId())
                .eq(OAuth2RefreshTokenDO::getRefreshToken, locked.getRefreshToken())
                .eq(OAuth2RefreshTokenDO::getTenantId, locked.getTenantId())
                .gt(OAuth2RefreshTokenDO::getExpiresTime, now)
                .lt(OAuth2RefreshTokenDO::getExpiresTime, expiresTime));
    }

    /**
     * 物理删除指定过期时间之前的刷新令牌
     *
     * @param expiresTime 最大时间
     * @param limit       删除条数，防止一次删除太多
     * @return 删除条数
     */
    @Delete("DELETE FROM system_oauth2_refresh_token WHERE id IN (SELECT id FROM system_oauth2_refresh_token WHERE expires_time < #{expiresTime} ORDER BY id LIMIT #{limit})")
    Integer deleteByExpiresTimeLt(@Param("expiresTime") LocalDateTime expiresTime, @Param("limit") Integer limit);
}
