package com.webapp.bidtrax.bid;


import com.webapp.bidtrax.bid.dto.BidResponse;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BidService {

    private static final int MAX_RETRIES = 3;

    private final BidAttemptService bidAttemptService;
    private final Clock clock;
    private final BidRepository bidRepository;

    public Bid placeBid(Long auctionId, Long bidderId, BigDecimal amount){

        Instant now=Instant.now(clock);

        for(int attempt=1;attempt<=MAX_RETRIES;attempt++){
            try{
                return bidAttemptService.placeBidOnce(auctionId, bidderId, amount, now);
            }catch(ObjectOptimisticLockingFailureException e){
                if(attempt==MAX_RETRIES){
                    throw new IllegalStateException("Could not place bid due to high concurrency, try again",e);
                }
            }
        }
        throw new IllegalStateException("Unexpected retry exit");
    }

    @Transactional
    public List<BidResponse> getBidsForAuction(Long auctionId){
        return bidRepository.findByAuctionIdOrderByAmountDesc(auctionId)
                .stream()
                .map(BidResponse::from)
                .toList();
    }
}
