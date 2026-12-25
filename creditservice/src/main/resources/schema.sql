CREATE TABLE IF NOT EXISTS credit_request (
 reference varchar(50) PRIMARY KEY, client_id varchar(100) NOT NULL,
 amount numeric(15,2) NOT NULL CHECK(amount>0), duration integer NOT NULL CHECK(duration BETWEEN 1 AND 360),
 channel varchar(10) NOT NULL CHECK(channel IN ('ANGULAR','TELEGRAM')), status varchar(12) NOT NULL CHECK(status IN ('PENDING','ACCEPTED','REFUSED')),
 submitted_at timestamptz NOT NULL, decided_at timestamptz, reason text, advisor_id varchar(100),
 request_id uuid NOT NULL, UNIQUE(client_id,request_id));
CREATE INDEX IF NOT EXISTS credit_client_idx ON credit_request(client_id,submitted_at);
CREATE TABLE IF NOT EXISTS telegram_link (telegram_id bigint PRIMARY KEY, client_id varchar(100) UNIQUE NOT NULL);
CREATE TABLE IF NOT EXISTS telegram_code (code_hash varchar(64) PRIMARY KEY, client_id varchar(100) NOT NULL UNIQUE, expires_at timestamptz NOT NULL);
CREATE TABLE IF NOT EXISTS credit_outbox (event_id uuid PRIMARY KEY, reference varchar(50) NOT NULL, topic varchar(50) NOT NULL, payload text NOT NULL, created_at timestamptz NOT NULL DEFAULT now(), published_at timestamptz);
