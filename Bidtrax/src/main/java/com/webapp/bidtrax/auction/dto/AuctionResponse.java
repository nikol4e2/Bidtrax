package com.webapp.bidtrax.auction.dto;

import com.webapp.bidtrax.auction.Auction;
import com.webapp.bidtrax.auction.AuctionStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record AuctionResponse(
        Long id,
        String title,
        String description,
        BigDecimal startingPrice,
        BigDecimal currentPrice,
        AuctionStatus status,
        Instant endsAt,
        Long sellerId,
        String sellerDisplayName,
        Long winnerId,
        Instant createdAt
) {
    public static AuctionResponse from(Auction auction) {
        return new AuctionResponse(
                auction.getId(),
                auction.getTitle(),
                auction.getDescription(),
                auction.getStartingPrice(),
                auction.getCurrentPrice(),
                auction.getStatus(),
                auction.getEndsAt(),
                auction.getSeller().getId(),
                auction.getSeller().getDisplayName(),
                auction.getWinner() != null ? auction.getWinner().getId() : null,
                auction.getCreatedAt()
        );
    }
}
