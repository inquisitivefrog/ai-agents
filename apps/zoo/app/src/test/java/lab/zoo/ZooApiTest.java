package lab.zoo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** End-to-end API behaviour with H2 + direct event mode (counters applied in-request). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class ZooApiTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Test
    void visitorJourneyCountsSearchAndRead() throws Exception {
        long search0 = count("lion", "search"), read0 = count("lion", "read");

        String ticket = json.readTree(mvc.perform(post("/api/tickets").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"CHILD\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.priceCents").value(1995))
                .andReturn().getResponse().getContentAsString()).get("id").asString();

        MvcResult map = mvc.perform(get("/api/map").param("favorite", "BIG_CATS").param("ticket", ticket))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("image/svg+xml"))
                .andReturn();
        String svg = map.getResponse().getContentAsString();
        assertThat(svg).contains("data-site=\"lion\"").contains("area highlighted\" data-type=\"BIG_CATS\"");
        assertThat(svg.split("area highlighted", -1)).hasSize(2); // only the Big Cats area

        // the generated image for the lion exhibit (images/individual/big_cats/zoo_lion.jpeg)
        mvc.perform(get("/api/sites/lion/visit").param("ticket", ticket))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(header().doesNotExist("X-Zoo-Image-Placeholder"))
                .andExpect(header().string("X-Zoo-Site", "lion"))
                .andExpect(header().string("X-Zoo-Animal", "Lion"));

        assertThat(count("lion", "search")).isEqualTo(search0 + 1);
        assertThat(count("lion", "read")).isEqualTo(read0 + 1);

        mvc.perform(get("/api/tickets/" + ticket))
                .andExpect(jsonPath("$.ticket.favoriteType").value("BIG_CATS"))
                .andExpect(jsonPath("$.visits[0].siteCode").value("lion"));

        mvc.perform(get("/api/stats/visitation")).andExpect(jsonPath("$.ticketsSold").isNumber());
        mvc.perform(get("/api/stats/popularity")).andExpect(jsonPath("$[0].source").value("mysql"));
    }

    @Test
    void visitWithoutValidTicketIsRejected() throws Exception {
        mvc.perform(get("/api/sites/lion/visit")).andExpect(status().isForbidden());
        mvc.perform(get("/api/sites/lion/visit").param("ticket", "nope")).andExpect(status().isForbidden());
        mvc.perform(get("/api/sites/no-such-site/visit").param("ticket", "x")).andExpect(status().isNotFound());
    }

    @Test
    void zookeeperLifecycleCountsCreateUpdateDelete() throws Exception {
        String site = "penguin";
        long c0 = count(site, "create"), u0 = count(site, "update"), d0 = count(site, "delete");

        long id = json.readTree(mvc.perform(post("/api/sites/" + site + "/animals").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Waddles\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.species").value("Penguin"))
                .andExpect(jsonPath("$.imageName").value("penguin"))
                .andReturn().getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/sites/" + site + "/care").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"animalId\":" + id + ",\"type\":\"FEEDING\",\"keeper\":\"sam\",\"notes\":\"2kg fish\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/sites/" + site + "/care").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"WASTE_SAMPLE\",\"keeper\":\"sam\"}"))
                .andExpect(status().isCreated());
        mvc.perform(put("/api/sites/" + site + "/animals/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Sir Waddles\"}"))
                .andExpect(jsonPath("$.name").value("Sir Waddles"));
        mvc.perform(delete("/api/sites/" + site + "/animals/" + id)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/sites/" + site + "/animals/" + id)).andExpect(status().isNotFound());

        assertThat(count(site, "create")).isEqualTo(c0 + 1);
        assertThat(count(site, "update")).isEqualTo(u0 + 3);
        assertThat(count(site, "delete")).isEqualTo(d0 + 1);
    }

    @Test
    void buyingTheWrongAnimalForAnExhibitConflicts() throws Exception {
        mvc.perform(post("/api/sites/penguin/animals").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Leo\",\"animalType\":\"BIG_CATS\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/sites/penguin/animals").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Leo\",\"species\":\"Lion\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/sites/penguin/animals").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"species\":\"x\",\"imageName\":\"../etc/passwd\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void actuatorExposesPrometheusMetrics() throws Exception {
        mvc.perform(get("/api/search").param("type", "POLAR")).andExpect(jsonPath("$.length()").value(9));
        mvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("type=\"polar\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("zoo_site_operations_total")));
    }

    @Test
    void typeStatsRollUpExhibitVisitsAndFavoritePicks() throws Exception {
        String ticket = json.readTree(mvc.perform(post("/api/tickets").contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"CHILD\"}")).andReturn().getResponse().getContentAsString()).get("id").asString();
        mvc.perform(get("/api/map").param("favorite", "OPEN_SEA").param("ticket", ticket)).andExpect(status().isOk());
        for (String exhibit : new String[]{"great-white-shark", "great-white-shark", "dolphin"}) {
            mvc.perform(get("/api/sites/" + exhibit + "/visit").param("ticket", ticket)).andExpect(status().isOk());
        }
        JsonNode types = json.readTree(mvc.perform(get("/api/stats/types")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(types).hasSize(8);
        JsonNode sea = null;
        for (JsonNode t : types) {
            if (t.get("type").asString().equals("OPEN_SEA")) sea = t;
        }
        assertThat(sea).isNotNull();
        assertThat(sea.get("exhibits").asInt()).isEqualTo(13);
        assertThat(sea.get("visits").asLong()).isGreaterThanOrEqualTo(3);
        assertThat(sea.get("favoriteSelections").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(sea.get("topExhibit").asString()).isEqualTo("Great White Shark");

        mvc.perform(get("/api/animal-types")).andExpect(jsonPath("$.length()").value(8))
                .andExpect(jsonPath("$[0].imageUrl").value("api/animal-types/BIG_CATS/image"));
        mvc.perform(get("/api/animal-types/OPEN_SEA/image")).andExpect(content().contentType("image/jpeg"));
    }

    private long count(String site, String op) throws Exception {
        JsonNode all = json.readTree(mvc.perform(get("/api/stats/sites")).andReturn().getResponse().getContentAsString());
        for (JsonNode n : all) {
            if (n.get("code").asString().equals(site)) {
                return n.get(op).asLong();
            }
        }
        throw new AssertionError("site not found: " + site);
    }
}
