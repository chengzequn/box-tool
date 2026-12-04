package com.boxtool.framework.quota;

import java.time.LocalDateTime;

/**
 * 某身份在某工具上的配额快照。
 *
 * @param dailyLimit 每日上限
 * @param used       已使用次数
 * @param remain     剩余次数
 * @param resetAt    配额重置时间
 */
public record QuotaSnapshot(int dailyLimit, int used, int remain, LocalDateTime resetAt) {
}
