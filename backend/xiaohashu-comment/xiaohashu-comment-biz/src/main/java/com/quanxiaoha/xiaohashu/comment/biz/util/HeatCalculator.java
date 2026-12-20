package com.quanxiaoha.xiaohashu.comment.biz.util;

import java.math.BigDecimal;

public final class HeatCalculator {
    private static final BigDecimal LIKE_WEIGHT = new BigDecimal("0.70");
    private static final BigDecimal CHILD_WEIGHT = new BigDecimal("0.30");

    private HeatCalculator() {}

    // 只有一级评论计算热度。所有子评论都计入，包括回复下的回复。
    public static BigDecimal calculateHeat(long likeCount, long childCommentCount) {
        return LIKE_WEIGHT.multiply(BigDecimal.valueOf(likeCount))
                .add(CHILD_WEIGHT.multiply(BigDecimal.valueOf(childCommentCount)));
    }
}
