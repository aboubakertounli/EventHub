package ma.inpt.eventhub.catalog.application.port;

import java.util.function.Supplier;

/** Lets use cases demarcate a unit of work without knowing the transaction technology. */
public interface TransactionPort {

    <T> T execute(Supplier<T> work);

    default void run(Runnable work) {
        execute(() -> {
            work.run();
            return null;
        });
    }
}