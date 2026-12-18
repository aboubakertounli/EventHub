package ma.inpt.eventhub.notification.application.port.in;

/** Delivers the notifications that are due. */
public interface DispatchNotificationsUseCase {

    /** @return the number of notifications processed in this run */
    int dispatchDue();
}