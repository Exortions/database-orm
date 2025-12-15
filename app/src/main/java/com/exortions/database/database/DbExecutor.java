package com.exortions.database.database;

import lombok.Getter;

import java.util.concurrent.*;

@Getter
public class DbExecutor {

    private final ExecutorService pool;

    public DbExecutor(int threads) {
        this.pool = new ThreadPoolExecutor(
                threads, threads, 60, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(10000),
                r -> {
                    Thread thread = new Thread(r, "Skyblock-Database");
                    thread.setDaemon(true);
                    return thread;
                },
                new ThreadPoolExecutor.AbortPolicy()
        );
    }

    public <T> CompletableFuture<T> supply(Callable<T> task) {
        return CompletableFuture.supplyAsync(() -> {
            try { return task.call(); }
            catch(Exception ex) { throw new CompletionException(ex); }
        }, pool);
    }

    public CompletableFuture<Void> run(Runnable task) {
        return CompletableFuture.runAsync(task, pool);
    }

    public void shutdown() {
        pool.shutdown();
    }

}
