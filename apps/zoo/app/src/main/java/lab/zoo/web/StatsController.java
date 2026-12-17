package lab.zoo.web;

import lab.zoo.service.StatsService;
import lab.zoo.service.TicketService;
import lab.zoo.service.Views.Popularity;
import lab.zoo.service.Views.SiteCounts;
import lab.zoo.service.Views.TypeStats;
import lab.zoo.service.Views.Visitation;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/stats")
public class StatsController {

    private final StatsService stats;
    private final TicketService tickets;

    public StatsController(StatsService stats, TicketService tickets) {
        this.stats = stats;
        this.tickets = tickets;
    }

    /** CRUDS totals per attraction site. */
    @GetMapping("/sites")
    public List<SiteCounts> sites() {
        return stats.siteCounts();
    }

    /** Animal-type (map area) popularity: visits, visits per exhibit, favorite picks. */
    @GetMapping("/types")
    public List<TypeStats> types() {
        return stats.typeStats();
    }

    /** Exhibit popularity ranked by visits. */
    @GetMapping("/popularity")
    public List<Popularity> popularity(@RequestParam(defaultValue = "10") int limit) {
        return stats.popularity(Math.clamp(limit, 1, 100));
    }

    /** User visitation by purchased ticket for one day (default: today). */
    @GetMapping("/visitation")
    public Visitation visitation(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate day) {
        return tickets.visitation(day == null ? tickets.today() : day);
    }
}
