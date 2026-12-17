package cn.iocoder.yudao.module.system.controller.admin.auth.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import cn.iocoder.yudao.framework.common.validation.Mobile;
import cn.iocoder.yudao.module.system.enums.sms.SmsSceneEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

@Schema(description = "管理后台 - 发送手机验证码 Request VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuthSmsSendReqVO extends CaptchaVerificationReqVO {

    @Schema(description = "手机号", requiredMode = Schema.RequiredMode.REQUIRED, example = "13900000000")
    @NotEmpty(message = "手机号不能为空")
    @Mobile
    private String mobile;

    @Schema(description = "短信场景（登录 21，重置密码 23）", requiredMode = Schema.RequiredMode.REQUIRED, example = "21")
    @NotNull(message = "发送场景不能为空")
    private Integer scene;

    @JsonIgnore
    @AssertTrue(message = "短信场景无效")
    public boolean isAdminScene() {
        return SmsSceneEnum.ADMIN_MEMBER_LOGIN.getScene().equals(scene)
                || SmsSceneEnum.ADMIN_MEMBER_RESET_PASSWORD.getScene().equals(scene);
    }

}
