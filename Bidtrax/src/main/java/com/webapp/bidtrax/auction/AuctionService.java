package com.webapp.bidtrax.auction;


import com.webapp.bidtrax.auction.dto.AuctionResponse;
import com.webapp.bidtrax.auction.dto.CreateAuctionRequest;
import com.webapp.bidtrax.bid.BidRepository;
import com.webapp.bidtrax.user.User;
import com.webapp.bidtrax.user.UserRepository;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class AuctionService {

    private final AuctionRepository auctionRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    @Transactional
    public AuctionResponse createAuction(CreateAuctionRequest request, Long sellerId){
        if(!request.endsAt().isAfter(Instant.now(clock)))
        {
            throw new IllegalArgumentException("Auction end time must be in the future");
        }

        User seller = userRepository.findById(sellerId).orElseThrow(
                ()-> new IllegalArgumentException("Seller not found")
        );

        Auction auction = new Auction(
                request.title(),
                request.description(),
                request.startingPrice(),
                request.endsAt(),
                seller
        );

        Auction saved=auctionRepository.save(auction);
        return AuctionResponse.from(saved);
    }

    @Transactional(readOnly=true)
    public Page<AuctionResponse> getActiveAuctions(Pageable pageable){
        return auctionRepository.findByStatus(AuctionStatus.ACTIVE, pageable)
                .map(AuctionResponse::from);
    }

    @Transactional(readOnly = true)
    public AuctionResponse getAuctionById(Long id){
        return AuctionResponse.from(auctionRepository.findById(id)
                .orElseThrow(()-> new IllegalArgumentException("Auction not found")));
    }
}
