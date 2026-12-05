CREATE TABLE users (
                       id BIGSERIAL PRIMARY KEY,
                       email VARCHAR(255) NOT NULL UNIQUE,
                       display_name VARCHAR(255) NOT NULL,
                       password VARCHAR(255) NOT NULL,
                       created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE auctions (
                          id BIGSERIAL PRIMARY KEY,
                          title VARCHAR(255) NOT NULL,
                          description TEXT,
                          starting_price NUMERIC(19, 2) NOT NULL,
                          current_price NUMERIC(19, 2) NOT NULL,
                          status VARCHAR(20) NOT NULL,
                          ends_at TIMESTAMP WITH TIME ZONE NOT NULL,
                          seller_id BIGINT NOT NULL REFERENCES users(id),
                          winner_id BIGINT REFERENCES users(id),
                          version BIGINT NOT NULL DEFAULT 0,
                          created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE bids (
                      id BIGSERIAL PRIMARY KEY,
                      amount NUMERIC(19, 2) NOT NULL,
                      auction_id BIGINT NOT NULL REFERENCES auctions(id),
                      bidder_id BIGINT NOT NULL REFERENCES users(id),
                      created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_auctions_status_ends_at ON auctions(status, ends_at);
CREATE INDEX idx_bids_auction_id ON bids(auction_id);