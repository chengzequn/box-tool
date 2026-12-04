package com.boxtool.tool.net;

/**
 * 一次重定向跳转。
 *
 * @param statusCode 跳转前的状态码
 * @param fromUrl    跳转前地址
 * @param location   响应头 Location
 */
public record RedirectHop(int statusCode, String fromUrl, String location) {
}
