package com.boxtool.tool.support;

/**
 * 结果明细项，用于前端以「名称-值」列表形式统一展示各工具的输出指标。
 *
 * @param label 指标名称
 * @param value 指标值
 */
public record ResultDetail(String label, String value) {
}
