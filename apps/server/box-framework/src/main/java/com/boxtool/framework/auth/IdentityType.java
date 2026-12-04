package com.boxtool.framework.auth;

/**
 * 调用方身份类型。
 */
public enum IdentityType {

    /**
     * 未登录的匿名用户，按设备指纹识别
     */
    ANONYMOUS,

    /**
     * 已登录的会员用户（后续接入芋道会员体系）
     */
    MEMBER
}
