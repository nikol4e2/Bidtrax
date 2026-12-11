package com.webapp.bidtrax.auction.dto;

public record AuctionBroadcastMessage(
        String destination,
        Object payload
) {
}
