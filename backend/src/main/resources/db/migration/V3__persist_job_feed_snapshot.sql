CREATE TABLE job_feed_snapshots (
    snapshot_key VARCHAR(32) PRIMARY KEY,
    jobs_json TEXT NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
