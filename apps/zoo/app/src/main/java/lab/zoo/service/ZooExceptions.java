package lab.zoo.service;

public final class ZooExceptions {

    private ZooExceptions() {
    }

    public static class NotFound extends RuntimeException {
        public NotFound(String message) {
            super(message);
        }
    }

    /** Ticket unknown, or not valid today. */
    public static class TicketRejected extends RuntimeException {
        public TicketRejected(String message) {
            super(message);
        }
    }

    public static class Conflict extends RuntimeException {
        public Conflict(String message) {
            super(message);
        }
    }
}
