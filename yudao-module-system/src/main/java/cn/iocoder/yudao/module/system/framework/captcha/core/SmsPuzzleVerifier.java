package cn.iocoder.yudao.module.system.framework.captcha.core;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.system.controller.admin.captcha.CaptchaController;
import com.anji.captcha.model.vo.CaptchaVO;
import com.anji.captcha.service.CaptchaService;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.AUTH_LOGIN_CAPTCHA_CODE_ERROR;

/** 短信发码必须完成拼图，不受口令登录的验证码开关影响。 */
@Component
public class SmsPuzzleVerifier {

    @Resource
    private CaptchaService captchaService;
    @Resource
    private StringRedisTemplate redis;

    public void issueMemberPuzzle(String token) {
        redis.opsForValue().set("member:captcha:puzzle:" + token, "1", Duration.ofSeconds(120));
    }

    /** 会员端一次提交拼图与发码，组件生成的二次凭证也须在同一次请求中核销。 */
    public boolean checkMember(CaptchaVO puzzle, String verification) {
        if (redis.opsForValue().getAndDelete("member:captcha:puzzle:" + puzzle.getToken()) == null) {
            return false;
        }
        return captchaService.check(puzzle).isSuccess() && consume(verification);
    }

    public void verify(String verification) {
        if (verification == null || verification.isBlank() || verification.length() > 512) {
            throw exception(AUTH_LOGIN_CAPTCHA_CODE_ERROR, "请完成滑动拼图");
        }
        if (!consume(verification)) {
            throw exception(AUTH_LOGIN_CAPTCHA_CODE_ERROR, "拼图已失效，请重新验证");
        }
    }

    public static CaptchaVO verificationRequest(String verification) {
        CaptchaVO challenge = new CaptchaVO();
        challenge.setCaptchaType("blockPuzzle");
        challenge.setCaptchaVerification(verification);
        // 二次校验直接按 clientUid 限频，组件不会像取图、对齐时那样自动填入客户端标识。
        var request = ServletUtils.getRequest();
        if (request != null) {
            challenge.setClientUid(DigestUtil.sha256Hex(CaptchaController.getRemoteId(request)));
        }
        return challenge;
    }

    private boolean consume(String verification) {
        CaptchaVO challenge = verificationRequest(verification);
        // 组件的二次校验分开判断和删除凭证。只有首个通过校验的请求能继续发码。
        return captchaService.verification(challenge).isSuccess()
                && Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(
                        "sms:captcha:used:" + DigestUtil.sha256Hex(verification), "1", Duration.ofMinutes(3)));
    }
}
