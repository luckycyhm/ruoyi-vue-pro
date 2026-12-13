package cn.iocoder.yudao.module.pay.dal.mysql.order;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.pay.controller.admin.order.vo.PayOrderExportReqVO;
import cn.iocoder.yudao.module.pay.controller.admin.order.vo.PayOrderPageReqVO;
import cn.iocoder.yudao.module.pay.dal.dataobject.order.PayOrderDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface PayOrderMapper extends BaseMapperX<PayOrderDO> {

    default PageResult<PayOrderDO> selectPage(PayOrderPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<PayOrderDO>()
                .eqIfPresent(PayOrderDO::getAppId, reqVO.getAppId())
                .eqIfPresent(PayOrderDO::getChannelCode, reqVO.getChannelCode())
                .likeIfPresent(PayOrderDO::getMerchantOrderId, reqVO.getMerchantOrderId())
                .likeIfPresent(PayOrderDO::getChannelOrderNo, reqVO.getChannelOrderNo())
                .likeIfPresent(PayOrderDO::getNo, reqVO.getNo())
                .eqIfPresent(PayOrderDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(PayOrderDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(PayOrderDO::getId));
    }

    default List<PayOrderDO> selectList(PayOrderExportReqVO reqVO) {
        return selectList(new LambdaQueryWrapperX<PayOrderDO>()
                .eqIfPresent(PayOrderDO::getAppId, reqVO.getAppId())
                .eqIfPresent(PayOrderDO::getChannelCode, reqVO.getChannelCode())
                .likeIfPresent(PayOrderDO::getMerchantOrderId, reqVO.getMerchantOrderId())
                .likeIfPresent(PayOrderDO::getChannelOrderNo, reqVO.getChannelOrderNo())
                .likeIfPresent(PayOrderDO::getNo, reqVO.getNo())
                .eqIfPresent(PayOrderDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(PayOrderDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(PayOrderDO::getId));
    }

    default Long selectCountByAppId(Long appId) {
        return selectCount(PayOrderDO::getAppId, appId);
    }

    default PayOrderDO selectByAppIdAndMerchantOrderId(Long appId, String merchantOrderId) {
        return selectOne(PayOrderDO::getAppId, appId,
                PayOrderDO::getMerchantOrderId, merchantOrderId);
    }

    default PayOrderDO selectByNo(String no) {
        return selectOne(PayOrderDO::getNo, no);
    }

    /** 不过滤已删除的渠道尝试，只要曾提交就不能走无渠道分支。 */
    default int closeExpiredUnsubmitted(Long id, String merchantOrderId, Long userId, Integer userType, Integer price,
                                         Integer waiting, Integer closed, LocalDateTime now) {
        return update(new PayOrderDO().setStatus(closed), new LambdaQueryWrapper<PayOrderDO>()
                .eq(PayOrderDO::getId, id)
                .eq(PayOrderDO::getMerchantOrderId, merchantOrderId)
                .eq(PayOrderDO::getUserId, userId)
                .eq(PayOrderDO::getUserType, userType)
                .eq(PayOrderDO::getPrice, price).gt(PayOrderDO::getPrice, 0)
                .eq(PayOrderDO::getStatus, waiting).lt(PayOrderDO::getExpireTime, now)
                .eq(PayOrderDO::getRefundPrice, 0).isNull(PayOrderDO::getSuccessTime)
                .isNull(PayOrderDO::getExtensionId).isNull(PayOrderDO::getChannelId)
                .isNull(PayOrderDO::getChannelCode).isNull(PayOrderDO::getNo)
                .isNull(PayOrderDO::getChannelOrderNo).isNull(PayOrderDO::getChannelUserId)
                .isNull(PayOrderDO::getChannelFeeRate).isNull(PayOrderDO::getChannelFeePrice)
                .notExists("SELECT 1 FROM pay_order_extension WHERE order_id = {0}", id));
    }

    default int updateByIdAndStatus(Long id, Integer status, PayOrderDO update) {
        return update(update, new LambdaQueryWrapper<PayOrderDO>()
                .eq(PayOrderDO::getId, id).eq(PayOrderDO::getStatus, status));
    }

    default List<PayOrderDO> selectListByStatusAndExpireTimeLt(Integer status, LocalDateTime expireTime) {
        return selectList(new LambdaQueryWrapper<PayOrderDO>()
                .eq(PayOrderDO::getStatus, status)
                .lt(PayOrderDO::getExpireTime, expireTime));
    }

}
