package cn.iocoder.yudao.module.member.controller.app.auth.vo;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import cn.iocoder.yudao.framework.common.validation.Mobile;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.NotNull;

@Schema(description = "用户 APP - 发送手机验证码 Request VO")
@Data
public class AppAuthSmsSendReqVO {

    @Schema(description = "手机号", example = "15601691234")
    @Mobile
    private String mobile;

    @Schema(description = "发送场景,对应 SmsSceneEnum 枚举", example = "1")
    @NotNull(message = "发送场景不能为空")
    @Min(1)
    @Max(4)
    private Integer scene;

    @Schema(description = "滑动拼图验证凭证", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "请完成滑动拼图")
    private String captchaVerification;

}
