package com.futures.risk.domain;

/**
 * 持仓方向。
 */
public enum Side {
    LONG,
    SHORT;

    public Side opposite() {
        return this == LONG ? SHORT : LONG;
    }
}
