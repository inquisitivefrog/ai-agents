package lab.zoo.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lab.zoo.domain.TicketType;
import lab.zoo.service.TicketService;
import lab.zoo.service.Views.TicketDetail;
import lab.zoo.service.Views.TicketView;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    public record PurchaseRequest(@NotNull TicketType type) {
    }

    private final TicketService tickets;

    public TicketController(TicketService tickets) {
        this.tickets = tickets;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TicketView buy(@Valid @RequestBody PurchaseRequest req) {
        return tickets.buy(req.type());
    }

    @GetMapping("/{id}")
    public TicketDetail get(@PathVariable String id) {
        return tickets.get(id);
    }
}
