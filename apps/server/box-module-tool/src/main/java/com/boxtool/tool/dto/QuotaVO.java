package com.boxtool.tool.dto;

/**
 * 工具配额。
 *
 * @param dailyLimit 每日上限
 * @param used       已使用次数
 * @param remain     剩余次数
 * @param resetAt    重置时间
 */
public record QuotaVO(int dailyLimit, int used, int remain, String resetAt) {
}
