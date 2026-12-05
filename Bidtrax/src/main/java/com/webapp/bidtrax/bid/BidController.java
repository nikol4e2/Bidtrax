package com.webapp.bidtrax.bid;

import com.webapp.bidtrax.bid.dto.BidResponse;
import com.webapp.bidtrax.bid.dto.PlaceBidRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/auctions/{auctionId}/bids")
@RequiredArgsConstructor
public class BidController {
    private final BidService bidService;

    @PostMapping
    public ResponseEntity<BidResponse> placeBid(@PathVariable Long auctionId, @Valid @RequestBody PlaceBidRequest request) {
        Bid placeBid = bidService.placeBid(auctionId, request.bidderId(), request.amount());
        return ResponseEntity.status(HttpStatus.CREATED).body(BidResponse.from(placeBid));
    }

    @GetMapping
    public ResponseEntity<List<BidResponse>> getBidsForAuction(@PathVariable Long auctionId) {
        return ResponseEntity.ok(bidService.getBidsForAuction(auctionId));
    }

}