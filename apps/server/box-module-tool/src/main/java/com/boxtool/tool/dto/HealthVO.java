package com.boxtool.tool.dto;

/**
 * 服务端健康状态，供客户端探测"后端是否可用"以决定桌面端是否走本地通道。
 *
 * @param status  服务状态
 * @param app     应用名
 * @param time    服务端当前时间
 */
public record HealthVO(String status, String app, String time) {
}
