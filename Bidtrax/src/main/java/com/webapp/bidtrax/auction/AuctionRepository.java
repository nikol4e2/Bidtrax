package com.webapp.bidtrax.auction;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Date;
import java.util.List;

public interface AuctionRepository extends JpaRepository<Auction, Long> {
    Page<Auction> findByStatus(AuctionStatus status, Pageable pageable);
    List<Auction> findByStatusAndEndsAtLessThanEqual(AuctionStatus status, Instant now);
}
