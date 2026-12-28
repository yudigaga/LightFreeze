package io.github.yudigaga.lightfreeze.ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import static org.junit.Assert.*;

public class CatalogRefreshTest {
    @Test public void catalogCanBeReadWhileConfirmationIsPending() throws Exception {
        List<String> events = new ArrayList<>();
        CountDownLatch published = new CountDownLatch(1);
        CountDownLatch confirmation = new CountDownLatch(1);
        FutureTask<Runnable> refresh = new FutureTask<>(() -> CatalogRefresh.load(
                task -> new Thread(task).start(),
                () -> { confirmation.await(); return () -> events.add("confirmed"); },
                () -> () -> { events.add("catalog"); published.countDown(); },
                Runnable::run,
                () -> true));
        Thread worker = new Thread(refresh);
        worker.start();
        try {
            assertTrue(published.await(3, TimeUnit.SECONDS));
            assertEquals(List.of("catalog"), events);
            assertFalse(refresh.isDone());
            confirmation.countDown();
            refresh.get(3, TimeUnit.SECONDS).run();
            assertEquals(List.of("catalog", "confirmed"), events);
        } finally { confirmation.countDown(); worker.interrupt(); }
    }

    @Test public void packageChangeOrActivityRecreationDiscardsQueuedDirectory() throws Exception {
        ArrayDeque<Runnable> ui = new ArrayDeque<>();
        boolean[] current = {true};
        List<String> published = new ArrayList<>();
        Runnable complete = CatalogRefresh.load(Runnable::run, () -> () -> published.add("status"),
                () -> () -> published.add("old"), ui::add, () -> current[0]);
        current[0] = false;
        ui.remove().run();
        assertTrue(published.isEmpty());
        complete.run();
        assertEquals(List.of("status"), published);
    }
}
