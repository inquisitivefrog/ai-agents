package lab.zoo.events;

/** Where request threads hand off counted operations. */
public interface SiteEventSink {
    void publish(SiteEvent event);
}
