package cn.iocoder.yudao.module.system.service.sms;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.lang.Assert;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.core.KeyValue;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.module.system.framework.sms.core.client.SmsClient;
import cn.iocoder.yudao.module.system.framework.sms.core.client.dto.SmsReceiveRespDTO;
import cn.iocoder.yudao.module.system.framework.sms.core.client.dto.SmsSendRespDTO;
import cn.iocoder.yudao.module.system.framework.sms.core.enums.SmsChannelEnum;
import cn.iocoder.yudao.module.system.framework.sms.config.SmsCodeProperties;
import cn.iocoder.yudao.module.system.enums.sms.SmsSendStatusEnum;
import cn.iocoder.yudao.module.system.dal.mysql.sms.SmsCodeMapper;
import cn.iocoder.yudao.module.system.dal.dataobject.sms.SmsChannelDO;
import cn.iocoder.yudao.module.system.dal.dataobject.sms.SmsLogDO;
import cn.iocoder.yudao.module.system.dal.dataobject.sms.SmsTemplateDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.mq.message.sms.SmsSendMessage;
import cn.iocoder.yudao.module.system.mq.producer.sms.SmsProducer;
import cn.iocoder.yudao.module.system.service.member.MemberService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.google.common.annotations.VisibleForTesting;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.*;

/**
 * 短信发送 Service 发送的实现
 *
 * @author 芋道源码
 */
@Service
@Slf4j
public class SmsSendServiceImpl implements SmsSendService {

    @Resource
    private AdminUserService adminUserService;
    @Resource
    private MemberService memberService;
    @Resource
    private SmsChannelService smsChannelService;
    @Resource
    private SmsTemplateService smsTemplateService;
    @Resource
    private SmsLogService smsLogService;
    @Resource
    private SmsCodeMapper smsCodeMapper;
    @Resource
    private SmsCodeProperties smsCodeProperties;

    @Resource
    private SmsProducer smsProducer;

    @Override
    @DataPermission(enable = false) // 发送短信时，无需考虑数据权限
    public Long sendSingleSmsToAdmin(String mobile, Long userId, String templateCode, Map<String, Object> templateParams) {
        // 如果 mobile 为空，则加载用户编号对应的手机号
        if (StrUtil.isEmpty(mobile)) {
            AdminUserDO user = adminUserService.getUser(userId);
            if (user != null) {
                mobile = user.getMobile();
            }
        }
        // 执行发送
        return sendSingleSms(mobile, userId, UserTypeEnum.ADMIN.getValue(), templateCode, templateParams);
    }

    @Override
    public Long sendSingleSmsToMember(String mobile, Long userId, String templateCode, Map<String, Object> templateParams) {
        // 如果 mobile 为空，则加载用户编号对应的手机号
        if (StrUtil.isEmpty(mobile)) {
            mobile = memberService.getMemberUserMobile(userId);
        }
        // 执行发送
        return sendSingleSms(mobile, userId, UserTypeEnum.MEMBER.getValue(), templateCode, templateParams);
    }

    @Override
    public Long sendSingleSms(String mobile, Long userId, Integer userType,
                              String templateCode, Map<String, Object> templateParams) {
        return enqueue(mobile, userId, userType, templateCode, templateParams, null);
    }

    @Override
    public void sendVerificationCode(String mobile, String templateCode, Long codeId, String code) {
        if (codeId == null) throw exception(SMS_CODE_SEND_FAILURE);
        enqueue(mobile, null, null, templateCode, Map.of("code", code), codeId);
    }

    private Long enqueue(String mobile, Long userId, Integer userType, String templateCode,
                         Map<String, Object> templateParams, Long codeId) {
        // 校验短信模板是否合法
        SmsTemplateDO template = validateSmsTemplate(templateCode);
        // 校验短信渠道是否合法
        SmsChannelDO smsChannel = validateSmsChannel(template.getChannelId());

        // 校验手机号码是否存在
        mobile = validateMobile(mobile);
        // 构建有序的模板参数。为什么放在这个位置，是提前保证模板参数的正确性，而不是到了插入发送日志
        List<KeyValue<String, Object>> newTemplateParams = buildTemplateParams(template, templateParams);

        // 创建发送日志。如果模板被禁用，则不发送短信，只记录日志
        Boolean isSend = CommonStatusEnum.ENABLE.getStatus().equals(template.getStatus())
                && CommonStatusEnum.ENABLE.getStatus().equals(smsChannel.getStatus());
        // 调试机器人或缺少验证码参数的模板不能作为身份验证通道。
        if (codeId != null && (!isSend || SmsChannelEnum.DEBUG_DING_TALK.getCode().equals(smsChannel.getCode())
                || !Objects.equals(smsChannel.getCode(), template.getChannelCode())
                || newTemplateParams.stream().noneMatch(item -> "code".equals(item.getKey())))) {
            throw exception(SMS_CODE_SEND_FAILURE);
        }
        String content = smsTemplateService.formatSmsTemplateContent(template.getContent(), templateParams);
        Long sendLogId = smsLogService.createSmsLog(mobile, userId, userType, isSend, template, content, templateParams);

        // 发送 MQ 消息，异步执行发送短信
        if (isSend) {
            smsProducer.sendSmsSendMessage(sendLogId, mobile, template.getChannelId(),
                    template.getApiTemplateId(), newTemplateParams, codeId);
        }
        return sendLogId;
    }

    @VisibleForTesting
    SmsChannelDO validateSmsChannel(Long channelId) {
        // 获得短信模板。考虑到效率，从缓存中获取
        SmsChannelDO channelDO = smsChannelService.getSmsChannel(channelId);
        // 短信模板不存在
        if (channelDO == null) {
            throw exception(SMS_CHANNEL_NOT_EXISTS);
        }
        return channelDO;
    }

    @VisibleForTesting
    SmsTemplateDO validateSmsTemplate(String templateCode) {
        // 获得短信模板。考虑到效率，从缓存中获取
        SmsTemplateDO template = smsTemplateService.getSmsTemplateByCodeFromCache(templateCode);
        // 短信模板不存在
        if (template == null) {
            throw exception(SMS_SEND_TEMPLATE_NOT_EXISTS);
        }
        return template;
    }

    /**
     * 将参数模板，处理成有序的 KeyValue 数组
     * <p>
     * 原因是，部分短信平台并不是使用 key 作为参数，而是数组下标，例如说 <a href="https://cloud.tencent.com/document/product/382/39023">腾讯云</a>
     *
     * @param template       短信模板
     * @param templateParams 原始参数
     * @return 处理后的参数
     */
    @VisibleForTesting
    List<KeyValue<String, Object>> buildTemplateParams(SmsTemplateDO template, Map<String, Object> templateParams) {
        return template.getParams().stream().map(key -> {
            Object value = templateParams.get(key);
            if (value == null) {
                throw exception(SMS_SEND_MOBILE_TEMPLATE_PARAM_MISS, key);
            }
            return new KeyValue<>(key, value);
        }).collect(Collectors.toList());
    }

    @VisibleForTesting
    public String validateMobile(String mobile) {
        if (StrUtil.isEmpty(mobile)) {
            throw exception(SMS_SEND_MOBILE_NOT_EXISTS);
        }
        return mobile;
    }

    private SmsClient verificationClient(SmsSendMessage message, SmsLogDO stored) {
        var pending = smsCodeMapper.selectById(message.getCodeId());
        if (pending == null || !message.getMobile().equals(pending.getMobile())
                || !"".equals(pending.getCode()) || !Boolean.FALSE.equals(pending.getUsed())
                || !pending.getCreateTime().plus(smsCodeProperties.getExpireTimes()).isAfter(LocalDateTime.now())) return null;
        var last = smsCodeMapper.selectLastByMobile(pending.getMobile(), pending.getScene());
        if (last == null || !pending.getId().equals(last.getId())) return null;

        // 排队时的渠道和模板可能已停用或换绑，按入队日志核对，禁止旧消息流向其他渠道。
        if (!message.getMobile().equals(stored.getMobile()) || !message.getChannelId().equals(stored.getChannelId())
                || !message.getApiTemplateId().equals(stored.getApiTemplateId())) return null;
        var template = smsTemplateService.getSmsTemplate(stored.getTemplateId());
        if (template == null || !CommonStatusEnum.ENABLE.getStatus().equals(template.getStatus())
                || !stored.getTemplateCode().equals(template.getCode()) || !stored.getChannelId().equals(template.getChannelId())
                || !stored.getChannelCode().equals(template.getChannelCode())
                || !message.getApiTemplateId().equals(template.getApiTemplateId())
                || !template.getParams().equals(message.getTemplateParams().stream().map(KeyValue::getKey).toList())) return null;
        return smsChannelService.getVerificationClient(stored.getChannelId(), stored.getChannelCode());
    }

    @Override
    public void doSendSms(SmsSendMessage message) {
        SmsSendRespDTO response;
        try {
            SmsClient smsClient;
            if (message.getCodeId() == null) {
                smsClient = smsChannelService.getSmsClient(message.getChannelId());
            } else {
                var stored = smsLogService.getSmsLog(message.getLogId());
                if (stored == null || !Objects.equals(SmsSendStatusEnum.INIT.getStatus(), stored.getSendStatus())) return;
                smsClient = verificationClient(message, stored);
            }
            if (smsClient == null) {
                smsLogService.updateSmsSendResult(message.getLogId(), false, "NOT_SENT", "申请或渠道已失效", null, null);
                return;
            }
            response = smsClient.sendSms(message.getLogId(), message.getMobile(),
                    message.getApiTemplateId(), message.getTemplateParams());
            Assert.notNull(response);
        } catch (Throwable ex) {
            // SDK 异常可能含签名请求、手机号和验证码，保留可定位的日志编号和错误类型。
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            log.error("[doSendSms][日志编号({}) 通道异常({})]", message.getLogId(), ex.getClass().getSimpleName());
            smsLogService.updateSmsSendResult(message.getLogId(), false,
                    "EXCEPTION", ex.getClass().getSimpleName(), null, null);
            return;
        }
        boolean accepted = Boolean.TRUE.equals(response.getSuccess());
        if (accepted && message.getCodeId() != null) {
            String code = message.getTemplateParams().stream().filter(item -> "code".equals(item.getKey()))
                    .map(item -> String.valueOf(item.getValue())).findFirst().orElseThrow();
            smsLogService.acceptVerification(message.getLogId(), message.getCodeId(), message.getMobile(), code, response);
            return;
        }
        boolean sensitive = message.getTemplateParams().stream().anyMatch(item -> SmsLogServiceImpl.sensitive(item.getKey()));
        smsLogService.updateSmsSendResult(message.getLogId(), accepted, response.getApiCode(),
                sensitive ? null : response.getApiMsg(), response.getApiRequestId(), response.getSerialNo());
    }

    @Override
    public void receiveSmsStatus(String channelCode, String text) throws Throwable {
        // 获得渠道对应的 SmsClient 客户端
        SmsClient smsClient = smsChannelService.getSmsClient(channelCode);
        Assert.notNull(smsClient, "短信客户端({}) 不存在", channelCode);
        // 解析内容
        List<SmsReceiveRespDTO> receiveResults = smsClient.parseSmsReceiveStatus(text);
        if (CollUtil.isEmpty(receiveResults)) {
            return;
        }
        // 更新短信日志的接收结果. 因为量一般不大，所以先使用 for 循环更新
        receiveResults.forEach(result -> smsLogService.updateSmsReceiveResult(result.getLogId(), result.getSerialNo(),
                result.getSuccess(), result.getReceiveTime(), result.getErrorCode(), result.getErrorMsg()));
    }

}
