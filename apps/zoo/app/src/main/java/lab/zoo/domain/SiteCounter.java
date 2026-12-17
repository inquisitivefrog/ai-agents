package lab.zoo.domain;

import jakarta.persistence.*;

/** Durable CRUDS totals per site, maintained by the event consumer. */
@Entity
@Table(name = "site_counter")
public class SiteCounter {

    @Id
    @Column(name = "site_id")
    private Long siteId;

    @Column(name = "create_count", nullable = false)
    private long createCount;

    @Column(name = "read_count", nullable = false)
    private long readCount;

    @Column(name = "update_count", nullable = false)
    private long updateCount;

    @Column(name = "delete_count", nullable = false)
    private long deleteCount;

    @Column(name = "search_count", nullable = false)
    private long searchCount;

    protected SiteCounter() {
    }

    public Long getSiteId() { return siteId; }
    public long getCreateCount() { return createCount; }
    public long getReadCount() { return readCount; }
    public long getUpdateCount() { return updateCount; }
    public long getDeleteCount() { return deleteCount; }
    public long getSearchCount() { return searchCount; }
}
