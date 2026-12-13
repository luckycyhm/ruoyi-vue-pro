package cn.iocoder.yudao.module.pay.dal.redis.order;

import jakarta.annotation.Resource;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Repository;

import java.util.function.Supplier;

import static cn.iocoder.yudao.module.pay.dal.redis.RedisKeyConstants.PAY_ORDER_LOCK;

/**
 * 同一订单的提交、到期和关单共用的锁 Redis DAO
 *
 * @author HUIHUI
 */
@Repository
public class PayOrderLockRedisDAO {

    @Resource
    private RedissonClient redissonClient;

    public <V> V lock(Long orderId, Supplier<V> supplier) {
        String lockKey = formatKey(orderId);
        RLock lock = redissonClient.getLock(lockKey);
        // 由 Redisson 自动续期，避免等待渠道响应期间租期届满。
        lock.lock();
        try {
            return supplier.get();
        } finally {
            lock.unlock();
        }
    }

    private static String formatKey(Long orderId) {
        return String.format(PAY_ORDER_LOCK, orderId);
    }

}
