package com.webapp.bidtrax.bid;


import com.webapp.bidtrax.auction.Auction;
import com.webapp.bidtrax.auction.AuctionRepository;
import com.webapp.bidtrax.auction.AuctionStatus;
import com.webapp.bidtrax.realtime.AuctionUpdateEvent;
import com.webapp.bidtrax.user.User;
import com.webapp.bidtrax.user.UserRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class BidAttemptService {

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;


    @Transactional
    public Bid placeBidOnce(Long auctionId, Long bidderId, BigDecimal amount, Instant now){
        Auction auction = auctionRepository.findById(auctionId)
                .orElseThrow(()-> new IllegalArgumentException("Auction not found"));

        if (auction.getStatus() != AuctionStatus.ACTIVE || !auction.getEndsAt().isAfter(now)){
           throw new IllegalArgumentException("Auction is not active or has ended");
        }

        if(auction.getSeller().getId() == bidderId){
            throw new IllegalArgumentException("Seller cannot bid on own auction");
        }

        if(amount.compareTo(auction.getCurrentPrice())<=0)
        {
            throw new IllegalArgumentException("Bid amount must be greater than current price");
        }

        User bidder = userRepository.findById(bidderId)
                .orElseThrow(() -> new IllegalArgumentException("Bidder not found"));
        auction.updateCurrentPrice(amount);

        eventPublisher.publishEvent(new AuctionUpdateEvent(
                "BID_PLACED",
                auction.getId(),
                auction.getStatus(),
                auction.getCurrentPrice(),
                bidder.getId(),
                bidder.getDisplayName(),
                null,
                now
        ));

        return bidRepository.save(new Bid(amount, auction, bidder));

    }
}
