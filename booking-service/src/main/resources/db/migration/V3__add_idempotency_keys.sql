CREATE TABLE idempotency_keys (
                                  idempotency_key VARCHAR(100) PRIMARY KEY,
                                  response_body TEXT NOT NULL,
                                  status_code INT NOT NULL,
                                  created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);