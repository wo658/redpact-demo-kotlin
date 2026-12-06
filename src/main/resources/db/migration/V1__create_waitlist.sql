CREATE TABLE waitlist_entry (
    entry_id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    daycare_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    INDEX waitlist_order (daycare_id, entry_id)
);
