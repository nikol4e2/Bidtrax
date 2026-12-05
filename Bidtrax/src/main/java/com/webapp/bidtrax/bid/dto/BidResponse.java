package com.webapp.bidtrax.bid.dto;

import com.webapp.bidtrax.bid.Bid;

import java.math.BigDecimal;
import java.time.Instant;

public record BidResponse(
        Long id,
        BigDecimal amount,
        Long auctionId,
        Long bidderId,
        String bidderDisplayName,
        Instant createdAt
) {
    public static BidResponse from(Bid bid) {
        return new BidResponse(
                bid.getId(),
                bid.getAmount(),
                bid.getAuction().getId(),
                bid.getBidder().getId(),
                bid.getBidder().getDisplayName(),
                bid.getCreatedAt()
        );
    }
}
