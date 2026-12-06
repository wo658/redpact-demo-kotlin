-- Preserve the earliest signup when a legacy client retried a request.
DELETE later FROM waitlist_entry AS later
JOIN waitlist_entry AS earlier
  ON earlier.daycare_id = later.daycare_id
 AND earlier.user_id = later.user_id
 AND earlier.entry_id < later.entry_id;

ALTER TABLE waitlist_entry
    ADD CONSTRAINT unique_signup UNIQUE (daycare_id, user_id);
