CREATE TABLE IF NOT EXISTS notification(event_id uuid PRIMARY KEY, client_id varchar(100) NOT NULL, reference varchar(50) NOT NULL, status varchar(12) NOT NULL, reason text NOT NULL, created_at timestamptz NOT NULL DEFAULT now());
CREATE INDEX IF NOT EXISTS notification_client_idx ON notification(client_id,created_at);
