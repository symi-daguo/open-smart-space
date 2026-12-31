/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.system.framework.captcha.core;

import com.anji.captcha.model.common.ResponseModel;
import com.anji.captcha.model.vo.CaptchaVO;
import com.anji.captcha.service.CaptchaService;

import java.util.Properties;

/**
 * 验证码关闭时使用的空实现占位服务。
 *
 * <p>为什么需要它：上游 anji CaptchaService 在初始化时会把内置的 WenQuanZhengHei.ttf
 * 通过 {@link java.awt.Font#createFont(int, java.io.InputStream)} 拷贝到 JDK 临时目录（/tmp 下
 * `+~JF*.tmp`），而该 Font 被单例服务长期持有，JDK 的 DisposerRecord 要等 Font 被回收才会清理，
 * 结果是一份 12.85MB 的临时字体文件与其文件句柄在整个 JVM 生命周期内残留。
 *
 * <p>验证码关闭（默认）时不再构造上游那个带字体加载的服务，改用本占位实现，避免启动即产生临时字体文件；
 * 登录等流程在关闭状态下本就不会调用验证码校验（见 AdminAuthServiceImpl#doValidateCaptcha），
 * 这里的接口只做无害返回。验证码开启时由上游 CaptchaService Bean 生效，本占位不会参与装配。
 */
public class DisabledCaptchaService implements CaptchaService {

    @Override
    public void init(Properties properties) {
        // 无状态，无需初始化
    }

    @Override
    public ResponseModel get(CaptchaVO captchaVO) {
        return ResponseModel.successData(new CaptchaVO());
    }

    @Override
    public ResponseModel check(CaptchaVO captchaVO) {
        return ResponseModel.success();
    }

    @Override
    public ResponseModel verification(CaptchaVO captchaVO) {
        return ResponseModel.success();
    }

    @Override
    public String captchaType() {
        return "disabled";
    }

    @Override
    public void destroy(Properties properties) {
        // 无状态，无需清理
    }

}
