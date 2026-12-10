package com.webapp.bidtrax.realtime;

import com.webapp.bidtrax.auction.Auction;
import com.webapp.bidtrax.auction.AuctionStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record AuctionUpdateEvent(
        String eventType,          // "BID_PLACED" или "AUCTION_ENDED"
        Long auctionId,
        AuctionStatus status,
        BigDecimal currentPrice,
        Long highestBidderId,
        String highestBidderName,
        Long winnerId,
        Instant occurredAt
) {
}