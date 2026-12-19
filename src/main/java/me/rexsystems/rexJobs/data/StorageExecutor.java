package me.rexsystems.rexJobs.data;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Runs every database call on one background thread, in order. Nothing here touches the server thread.
 */
public final class StorageExecutor {

    @FunctionalInterface
    public interface SqlCall<T> {
        T call(SqlStorage storage) throws Exception;
    }

    private final SqlStorage storage;
    private final Logger logger;
    private final ExecutorService executor;

    public StorageExecutor(SqlStorage storage, Logger logger) {
        this.storage = storage;
        this.logger = logger;
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "RexJobs-Storage");
            thread.setDaemon(true);
            return thread;
        });
    }

    public SqlStorage storage() {
        return storage;
    }

    public <T> CompletableFuture<T> submit(String what, SqlCall<T> call) {
        CompletableFuture<T> future = new CompletableFuture<>();
        try {
            executor.execute(() -> {
                try {
                    future.complete(call.call(storage));
                } catch (Throwable failure) {
                    logger.log(Level.WARNING, "Storage error while " + what + ": " + failure.getMessage(), failure);
                    future.completeExceptionally(failure);
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException closed) {
            future.completeExceptionally(closed);
        }
        return future;
    }

    public CompletableFuture<Void> run(String what, SqlCall<?> call) {
        return submit(what, s -> {
            call.call(s);
            return null;
        });
    }

    /**
     * Finishes queued writes (up to the timeout) and closes the connection.
     */
    public void shutdown(long timeoutSeconds) {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(timeoutSeconds, TimeUnit.SECONDS)) {
                logger.warning("Storage did not finish within " + timeoutSeconds + "s; some changes may be lost.");
                executor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        storage.close();
    }
}
