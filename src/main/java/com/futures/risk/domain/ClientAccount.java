package com.futures.risk.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 客户账户：静态资金 + 当日输入（持仓、行情、已平仓成交）。
 *
 * <p>逐日盯市口径下，静态权益取上日结算后的客户权益（已包含上日及之前的全部盈亏），
 * 当日只叠加当日平仓盈亏、持仓盈亏与当日费用。</p>
 */
public final class ClientAccount {

    private final String clientId;
    private final String clientName;
    /** 上日结算后权益（静态权益/期初权益）。 */
    private final BigDecimal prevEquity;
    /** 当日实际占用的冻结保证金（如挂单冻结），计入可用资金扣减，演示默认 0。 */
    private final BigDecimal frozenMargin;
    private final List<Position> positions = new ArrayList<>();
    private final List<ClosedTrade> closedTrades = new ArrayList<>();

    private ClientAccount(Builder b) {
        if (b.clientId == null || b.clientId.isBlank()) {
            throw new IllegalArgumentException("客户号不能为空");
        }
        this.clientId = b.clientId;
        this.clientName = b.clientName == null ? b.clientId : b.clientName;
        this.prevEquity = b.prevEquity;
        this.frozenMargin = b.frozenMargin == null ? BigDecimal.ZERO : b.frozenMargin;
        this.positions.addAll(b.positions);
        this.closedTrades.addAll(b.closedTrades);
    }

    public String clientId() {
        return clientId;
    }

    public String clientName() {
        return clientName;
    }

    public BigDecimal prevEquity() {
        return prevEquity;
    }

    public BigDecimal frozenMargin() {
        return frozenMargin;
    }

    public List<Position> positions() {
        return Collections.unmodifiableList(positions);
    }

    public List<ClosedTrade> closedTrades() {
        return Collections.unmodifiableList(closedTrades);
    }

    public static Builder builder(String clientId) {
        return new Builder(clientId);
    }

    public static final class Builder {
        private final String clientId;
        private String clientName;
        private BigDecimal prevEquity = BigDecimal.ZERO;
        private BigDecimal frozenMargin = BigDecimal.ZERO;
        private final List<Position> positions = new ArrayList<>();
        private final List<ClosedTrade> closedTrades = new ArrayList<>();

        private Builder(String clientId) {
            this.clientId = clientId;
        }

        public Builder name(String clientName) {
            this.clientName = clientName;
            return this;
        }

        public Builder prevEquity(BigDecimal prevEquity) {
            this.prevEquity = prevEquity;
            return this;
        }

        public Builder prevEquity(double prevEquity) {
            return prevEquity(BigDecimal.valueOf(prevEquity));
        }

        public Builder frozenMargin(BigDecimal frozenMargin) {
            this.frozenMargin = frozenMargin;
            return this;
        }

        public Builder addPosition(Position p) {
            this.positions.add(p);
            return this;
        }

        public Builder addClosedTrade(ClosedTrade t) {
            this.closedTrades.add(t);
            return this;
        }

        public ClientAccount build() {
            return new ClientAccount(this);
        }
    }
}
