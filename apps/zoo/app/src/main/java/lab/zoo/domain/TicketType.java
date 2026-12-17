package lab.zoo.domain;

public enum TicketType {
    ADULT(2995), CHILD(1995), SENIOR(2495);

    private final int priceCents;

    TicketType(int priceCents) {
        this.priceCents = priceCents;
    }

    public int priceCents() {
        return priceCents;
    }
}
