package com.boxtool.framework.quota;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 配额配置，对应 application.yml 中的 {@code box.quota.*}。
 */
@Data
@ConfigurationProperties(prefix = "box.quota")
public class QuotaProperties {

    /**
     * 匿名用户每日可用次数
     */
    private int anonymousDailyLimit = 20;

    /**
     * 会员用户每日可用次数
     */
    private int memberDailyLimit = 200;

    /**
     * 按身份获取每日上限。
     *
     * @param member 是否为会员
     * @return 每日上限
     */
    public int limitOf(boolean member) {
        return member ? memberDailyLimit : anonymousDailyLimit;
    }
}
