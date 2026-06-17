package com.fivebit.tasks;

import java.util.concurrent.TimeUnit;

/**
 * 延迟执行任务抽象类
 *
 * 继承 Runnable，携带延迟时间和时间单位信息。
 * 用于 TaskService.submitBgTask() 提交需要延迟执行的任务。
 */
public abstract class DelayTask implements Runnable {

    private int delay;
    private TimeUnit timeUnit;

    public DelayTask(int delay, TimeUnit timeUnit) {
        this.delay = delay;
        this.timeUnit = timeUnit;
    }

    public int getDelay() {
        return delay;
    }

    public TimeUnit getTimeUnit() {
        return timeUnit;
    }

    @Override
    public String toString() {
        return "DelayTask{" +
                "delay=" + delay +
                ", timeUnit=" + timeUnit +
                '}';
    }
}
