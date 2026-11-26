package com.call91.call.domain;

import com.call91.global.common.BaseTimeEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "call_policy")
public class CallPolicy extends BaseTimeEntity {

    @Id
    @Column(name = "ktas_level")
    private Integer ktasLevel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CallMode mode;

    @Column(name = "initial_batch_size", nullable = false)
    private Integer initialBatchSize;

    @Column(name = "interval_sec", nullable = false)
    private Integer intervalSec;

    @Column(name = "add_count", nullable = false)
    private Integer addCount;

    protected CallPolicy() {
    }

    public CallPolicy(Integer ktasLevel, CallMode mode, Integer initialBatchSize, Integer intervalSec, Integer addCount) {
        this.ktasLevel = ktasLevel;
        this.mode = mode;
        this.initialBatchSize = initialBatchSize;
        this.intervalSec = intervalSec;
        this.addCount = addCount;
    }

    public Integer getKtasLevel() {
        return ktasLevel;
    }

    public CallMode getMode() {
        return mode;
    }

    public Integer getInitialBatchSize() {
        return initialBatchSize;
    }

    public Integer getIntervalSec() {
        return intervalSec;
    }

    public Integer getAddCount() {
        return addCount;
    }

    public void updatePolicy(CallMode mode, Integer initialBatchSize, Integer intervalSec, Integer addCount) {
        this.mode = mode;
        this.initialBatchSize = initialBatchSize;
        this.intervalSec = intervalSec;
        this.addCount = addCount;
    }
}
