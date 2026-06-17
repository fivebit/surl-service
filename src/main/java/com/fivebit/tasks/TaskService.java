package com.fivebit.tasks;

import com.fivebit.utils.Jlog;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 异步任务线程池管理
 *
 * 基于 ScheduledExecutorService 实现，核心线程数通过配置项 spiderdt.task-thread-nums 控制。
 * 提供两种提交方式：
 * <ul>
 *   <li>submit(Callable) — 立即执行异步任务</li>
 *   <li>submitBgTask(DelayTask) — 延迟执行异步任务</li>
 * </ul>
 */
@Service
public class TaskService {

    private int maxThreads;

    @Value("${spiderdt.task-thread-nums}")
    public void setMaxThreads(int num) {
        this.maxThreads = num;
    }

    private ScheduledExecutorService workerPool;

    /**
     * 初始化线程池（PostConstruct 确保 @Value 注入完成后才创建）
     *
     * 注意：不能将 workerPool 声明为 static final 并用 MAX_THREADS 初始化，
     * 因为 @Value 注入发生在 Spring 容器初始化阶段，而 static final 字段在类加载时已完成初始化，
     * 此时 MAX_THREADS 为默认值 0，会导致线程池创建失败。
     */
    @PostConstruct
    private void init() {
        // 兜底默认值：如果配置未加载，使用 32 作为默认值
        if (maxThreads <= 0) {
            maxThreads = 32;
            Jlog.warn("TaskService maxThreads not configured, using default: 32");
        }
        workerPool = Executors.newScheduledThreadPool(maxThreads, new WorkThreadFactory());
        Jlog.info("TaskService init, maxThreads:" + maxThreads);
    }

    /**
     * 提交延迟执行任务
     */
    public void submitBgTask(DelayTask delayTask) {
        workerPool.schedule(delayTask, delayTask.getDelay(), delayTask.getTimeUnit());
    }

    /**
     * 提交立即执行异步任务
     */
    public Future<?> submit(Callable<?> callable) {
        return workerPool.schedule(callable, 0, TimeUnit.NANOSECONDS);
    }

    @PreDestroy
    private void destroy() {
        Jlog.info("TaskService destroying...");
        workerPool.shutdownNow();
    }

    /**
     * 自定义线程工厂，线程命名格式：task-worker-{序号}
     */
    private static class WorkThreadFactory implements ThreadFactory {

        private final AtomicInteger num = new AtomicInteger(0);
        private final String THREAD_NAME_PREFIX = "task-worker-";

        @Override
        public Thread newThread(Runnable r) {
            String threadName = THREAD_NAME_PREFIX + num.getAndIncrement();
            Thread thread = new Thread(r, threadName);
            thread.setPriority(Thread.MAX_PRIORITY);
            return thread;
        }

    }
}
