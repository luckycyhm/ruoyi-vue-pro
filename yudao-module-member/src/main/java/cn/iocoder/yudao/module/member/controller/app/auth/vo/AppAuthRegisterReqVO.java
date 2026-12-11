package cn.iocoder.yudao.module.member.controller.app.auth.vo;

import cn.iocoder.yudao.framework.common.validation.Mobile;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.validator.constraints.Length;

@Schema(description = "用户 APP - 手机号 + 验证码 + 密码注册 Request VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AppAuthRegisterReqVO {

    @Schema(description = "手机号", requiredMode = Schema.RequiredMode.REQUIRED, example = "15601691300")
    @NotEmpty(message = "手机号不能为空")
    @Mobile
    private String mobile;

    @Schema(description = "手机验证码", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotEmpty(message = "手机验证码不能为空")
    @Length(min = 4, max = 8, message = "手机验证码长度为 4-8 位")
    @Pattern(regexp = "^[0-9]+$", message = "手机验证码必须都是数字")
    private String code;

    @Schema(description = "密码，6-15 位字母或数字", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "Caiyi2026")
    @NotEmpty(message = "密码不能为空")
    @Length(min = 6, max = 15, message = "密码长度为 6-15 位")
    @Pattern(regexp = "^[A-Za-z0-9]+$", message = "密码只能包含字母或数字")
    private String password;

    @Schema(description = "昵称；为空时沿用底座随机昵称", example = "彩易用户")
    @Length(max = 30, message = "昵称长度不能超过 30 位")
    private String nickname;
}
