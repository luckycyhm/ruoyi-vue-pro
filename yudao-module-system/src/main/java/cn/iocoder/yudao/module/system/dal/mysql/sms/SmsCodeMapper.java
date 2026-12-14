package cn.iocoder.yudao.module.system.dal.mysql.sms;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX;
import cn.iocoder.yudao.module.system.dal.dataobject.sms.SmsCodeDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;

@Mapper
public interface SmsCodeMapper extends BaseMapperX<SmsCodeDO> {

    /**
     * 获得手机号的最后一个手机验证码
     *
     * @param mobile 手机号
     * @param scene 发送场景，选填
     * @return 手机验证码
     */
    default SmsCodeDO selectLastByMobile(String mobile, Integer scene) {
        return selectOne(new QueryWrapperX<SmsCodeDO>()
                .eq("mobile", mobile)
                .eqIfPresent("scene", scene)
                .orderByDesc("id")
                .limitN(1));
    }

    /** 延迟回执只激活对应申请，不能覆盖新申请或已使用的记录。 */
    default int activate(Long id, String mobile, String code) {
        return update(null, new LambdaUpdateWrapper<SmsCodeDO>()
                .eq(SmsCodeDO::getId, id)
                .eq(SmsCodeDO::getMobile, mobile)
                .eq(SmsCodeDO::getCode, "")
                .eq(SmsCodeDO::getUsed, false)
                .set(SmsCodeDO::getCode, code));
    }

    default int consume(SmsCodeDO pending, String usedIp) {
        return update(null, new LambdaUpdateWrapper<SmsCodeDO>()
                .eq(SmsCodeDO::getId, pending.getId())
                .eq(SmsCodeDO::getUsed, false)
                // 校验后、消费前若已提交同场景的新申请，旧码不得再消费。
                .notExists("SELECT 1 FROM system_sms_code newer WHERE newer.mobile = {0} AND newer.scene = {1} "
                                + "AND newer.id > {2} AND newer.deleted = FALSE",
                        pending.getMobile(), pending.getScene(), pending.getId())
                .set(SmsCodeDO::getUsed, true)
                .set(SmsCodeDO::getUsedTime, LocalDateTime.now())
                .set(SmsCodeDO::getUsedIp, usedIp));
    }

}
