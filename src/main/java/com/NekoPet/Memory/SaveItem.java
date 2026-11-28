package com.NekoPet.Memory;

/**
 * 一条精确记忆的数据包，类似 C 的 struct
 * record 是 Java 16+ 的语法，自动生成构造、getter、equals、hashCode、toString
 */
public record SaveItem(
        String time,       // 例如 2026/2/1/20/30/1
        String player,
        String message,
        String reply,
        String affinity
) {
}