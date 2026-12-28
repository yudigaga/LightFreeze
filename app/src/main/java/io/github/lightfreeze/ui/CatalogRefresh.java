package io.github.yudigaga.lightfreeze.ui;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.function.BooleanSupplier;

final class CatalogRefresh {
    private CatalogRefresh() { }

    /** Enqueue read-only results before the foreground worker can release the write gate. */
    static Runnable load(Executor catalog, Callable<Runnable> check, Callable<Runnable> read,
                         Executor ui, BooleanSupplier current) throws Exception {
        FutureTask<Void> loading = new FutureTask<>(() -> {
            Runnable publish = read.call();
            ui.execute(() -> { if (current.getAsBoolean()) publish.run(); });
            return null;
        });
        catalog.execute(loading);
        try {
            return check.call();
        } finally {
            try { loading.get(); }
            catch (ExecutionException e) {
                if (e.getCause() instanceof Exception failure) throw failure;
                throw e;
            }
        }
    }
}
